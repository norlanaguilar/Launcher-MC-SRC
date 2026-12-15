using System;
using System.IO;
using System.Runtime.InteropServices;
using System.Threading;

class WasapiLoopbackRecorder
{
    [DllImport("ole32.dll")]
    static extern int CoInitializeEx(IntPtr pvReserved, uint dwCoInit);

    [ComImport, Guid("BCDE0395-E52F-467C-8E3D-C4579291692E")]
    class MMDeviceEnumerator { }

    [ComImport, Guid("A95664D2-9614-4F35-A746-DE8DB63617E6"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    interface IMMDeviceEnumerator
    {
        int NotImpl1();
        int GetDefaultAudioEndpoint(int dataFlow, int role, out IMMDevice ppDevice);
    }

    [ComImport, Guid("D666063F-1587-4E43-81F1-B948E807363F"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    interface IMMDevice
    {
        int Activate(ref Guid iid, int dwClsCtx, IntPtr pActivationParams, [MarshalAs(UnmanagedType.IUnknown)] out object ppInterface);
    }

    [ComImport, Guid("1CB9AD4C-DBFA-4c32-B178-C2F568A703B2"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    interface IAudioClient
    {
        int Initialize(int ShareMode, int StreamFlags, long hnsBufferDuration, long hnsPeriodicity, IntPtr pFormat, IntPtr AudioSessionGuid);
        int GetBufferSize(out uint pNumBufferFrames);
        int GetStreamLatency(out long phnsLatency);
        int GetCurrentPadding(out uint pNumPaddingFrames);
        int IsFormatSupported(int ShareMode, IntPtr pFormat, out IntPtr ppClosestMatch);
        int GetMixFormat(out IntPtr ppDeviceFormat);
        int GetDevicePeriod(out long phnsDefaultDevicePeriod, out long phnsMinimumDevicePeriod);
        int Start();
        int Stop();
        int Reset();
        int SetEventHandle(IntPtr eventHandle);
        int GetService(ref Guid riid, [MarshalAs(UnmanagedType.IUnknown)] out object ppv);
    }

    [ComImport, Guid("C8ADBD64-E71E-48a0-A4DE-185C395CD317"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    interface IAudioCaptureClient
    {
        int GetBuffer(out IntPtr ppData, out uint pNumFramesToRead, out uint pdwFlags, out ulong pu64DevicePosition, out ulong pu64QPCPosition);
        int ReleaseBuffer(uint NumFramesRead);
        int GetNextPacketSize(out uint pNumFramesInNextPacket);
    }

    [StructLayout(LayoutKind.Sequential)]
    struct WAVEFORMATEX
    {
        public ushort wFormatTag;
        public ushort nChannels;
        public uint nSamplesPerSec;
        public uint nAvgBytesPerSec;
        public ushort nBlockAlign;
        public ushort wBitsPerSample;
        public ushort cbSize;
    }

    static volatile bool running = true;

    static void Main(string[] args)
    {
        if (args.Length < 1)
        {
            Console.Error.WriteLine("Usage: loopback.exe <output.wav>");
            Environment.Exit(1);
        }

        string outPath = args[0];
        CoInitializeEx(IntPtr.Zero, 0);

        Thread stdinWatcher = new Thread(() =>
        {
            try
            {
                Console.In.ReadLine();
            }
            catch { }
            running = false;
        });
        stdinWatcher.IsBackground = true;
        stdinWatcher.Start();

        try
        {
            var enumerator = (IMMDeviceEnumerator)new MMDeviceEnumerator();
            IMMDevice device;
            Marshal.ThrowExceptionForHR(enumerator.GetDefaultAudioEndpoint(0, 0, out device)); // eRender, eConsole

            Guid iidAudioClient = new Guid("1CB9AD4C-DBFA-4c32-B178-C2F568A703B2");
            object audioClientObj;
            Marshal.ThrowExceptionForHR(device.Activate(ref iidAudioClient, 23, IntPtr.Zero, out audioClientObj));
            var audioClient = (IAudioClient)audioClientObj;

            IntPtr pwfx;
            Marshal.ThrowExceptionForHR(audioClient.GetMixFormat(out pwfx));
            WAVEFORMATEX wfx = (WAVEFORMATEX)Marshal.PtrToStructure(pwfx, typeof(WAVEFORMATEX));

            // AUDCLNT_SHAREMODE_SHARED = 0, AUDCLNT_STREAMFLAGS_LOOPBACK = 0x00020000
            long bufferDuration = 10000000; // 1 second in 100-ns units
            Marshal.ThrowExceptionForHR(audioClient.Initialize(0, 0x00020000, bufferDuration, 0, pwfx, IntPtr.Zero));

            Guid iidCapture = new Guid("C8ADBD64-E71E-48a0-A4DE-185C395CD317");
            object captureObj;
            Marshal.ThrowExceptionForHR(audioClient.GetService(ref iidCapture, out captureObj));
            var captureClient = (IAudioCaptureClient)captureObj;

            bool isFloat = (wfx.wFormatTag == 3) || (wfx.wFormatTag == 0xFFFE && wfx.wBitsPerSample == 32);
            ushort channels = wfx.nChannels;
            uint sampleRate = wfx.nSamplesPerSec;
            ushort outBits = 16;
            ushort outBlockAlign = (ushort)(channels * (outBits / 8));
            uint outByteRate = sampleRate * outBlockAlign;

            using (var fs = new FileStream(outPath, FileMode.Create, FileAccess.Write))
            using (var bw = new BinaryWriter(fs))
            {
                // Placeholder WAV header (44 bytes)
                bw.Write(new byte[44]);

                long dataBytes = 0;
                Marshal.ThrowExceptionForHR(audioClient.Start());

                byte[] silenceBuf = new byte[4096];

                while (running)
                {
                    Thread.Sleep(10);
                    uint packetLen = 0;
                    captureClient.GetNextPacketSize(out packetLen);
                    while (packetLen > 0 && running)
                    {
                        IntPtr pData;
                        uint framesAvailable;
                        uint flags;
                        ulong devPos, qpcPos;
                        int hr = captureClient.GetBuffer(out pData, out framesAvailable, out flags, out devPos, out qpcPos);
                        if (hr < 0) break;

                        int samples = (int)(framesAvailable * channels);
                        if ((flags & 0x2) != 0) // AUDCLNT_BUFFERFLAGS_SILENT
                        {
                            int bytesNeeded = samples * 2;
                            if (silenceBuf.Length < bytesNeeded) silenceBuf = new byte[bytesNeeded];
                            bw.Write(silenceBuf, 0, bytesNeeded);
                            dataBytes += bytesNeeded;
                        }
                        else if (isFloat && wfx.wBitsPerSample == 32)
                        {
                            float[] fBuf = new float[samples];
                            Marshal.Copy(pData, fBuf, 0, samples);
                            byte[] pcmBuf = new byte[samples * 2];
                            for (int i = 0; i < samples; i++)
                            {
                                float v = fBuf[i];
                                if (v > 1.0f) v = 1.0f;
                                else if (v < -1.0f) v = -1.0f;
                                short s = (short)(v * 32767.0f);
                                pcmBuf[i * 2] = (byte)(s & 0xFF);
                                pcmBuf[i * 2 + 1] = (byte)((s >> 8) & 0xFF);
                            }
                            bw.Write(pcmBuf, 0, pcmBuf.Length);
                            dataBytes += pcmBuf.Length;
                        }
                        else if (wfx.wBitsPerSample == 16)
                        {
                            int bytesCount = samples * 2;
                            byte[] raw = new byte[bytesCount];
                            Marshal.Copy(pData, raw, 0, bytesCount);
                            bw.Write(raw, 0, bytesCount);
                            dataBytes += bytesCount;
                        }

                        captureClient.ReleaseBuffer(framesAvailable);
                        captureClient.GetNextPacketSize(out packetLen);
                    }
                }

                audioClient.Stop();

                // Write final WAV header
                fs.Seek(0, SeekOrigin.Begin);
                bw.Write(System.Text.Encoding.ASCII.GetBytes("RIFF"));
                bw.Write((uint)(36 + dataBytes));
                bw.Write(System.Text.Encoding.ASCII.GetBytes("WAVE"));
                bw.Write(System.Text.Encoding.ASCII.GetBytes("fmt "));
                bw.Write((uint)16);
                bw.Write((ushort)1); // PCM
                bw.Write(channels);
                bw.Write(sampleRate);
                bw.Write(outByteRate);
                bw.Write(outBlockAlign);
                bw.Write(outBits);
                bw.Write(System.Text.Encoding.ASCII.GetBytes("data"));
                bw.Write((uint)dataBytes);
            }
        }
        catch (Exception ex)
        {
            Console.Error.WriteLine("Loopback error: " + ex.Message);
            Environment.Exit(2);
        }
    }
}
