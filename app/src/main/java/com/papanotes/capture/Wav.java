package com.papanotes.capture;

import java.io.*;
final class Wav {
    static void header(RandomAccessFile f, long bytes) throws IOException {
        f.seek(0); f.writeBytes("RIFF"); little(f, bytes+36,4); f.writeBytes("WAVEfmt ");
        little(f,16,4); little(f,1,2); little(f,1,2); little(f,16000,4); little(f,32000,4);
        little(f,2,2); little(f,16,2); f.writeBytes("data"); little(f,bytes,4);
    }
    static void little(RandomAccessFile f,long value,int count) throws IOException { for(int n=0;n<count;n++) f.write((int)(value >>> (8*n)) & 255); }
}
