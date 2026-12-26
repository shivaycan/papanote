package com.papanotes.capture;
import java.io.*;
import java.nio.file.*;
public final class CaptureCoreTest {
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static void main(String[] args)throws Exception{
        Endpoint silence=new Endpoint(700);
        check(silence.update(5900,0,100)==null,"continue through quiet audio");
        check("duration-limit".equals(silence.update(6000,0,100)),"quiet recording has fixed limit");
        Endpoint speech=new Endpoint(700);
        speech.update(100,1000,100);speech.update(200,1000,100);speech.update(300,1000,100);
        check(speech.heard(),"sustained sound detected");
        check(speech.update(1400,0,100)==null,"do not cut off before pause");
        check(speech.update(1500,0,100)==null,"pause does not end capture");
        Endpoint brief=new Endpoint(700);brief.update(100,1000,100);
        check(!brief.heard(),"one short click is not enough");
        Endpoint noisy=new Endpoint(700);
        for(int t=100;t<6000;t+=100)check(noisy.update(t,1000,100)==null,"continuous sound before limit");
        check("duration-limit".equals(noisy.update(6000,1000,100)),"noise has bounded duration");
        Path path=Files.createTempFile("papa-wav-test", ".wav");
        try(RandomAccessFile f=new RandomAccessFile(path.toFile(),"rw")){
            Wav.header(f,0);f.write(new byte[32000]);Wav.header(f,32000);
            check(f.length()==32044,"one second WAV size");f.seek(0);check(f.readInt()==0x52494646,"RIFF header");
            f.seek(40);int size=Integer.reverseBytes(f.readInt());check(size==32000,"finalized PCM length");
            f.seek(24);check(Integer.reverseBytes(f.readInt())==16000,"16kHz sample rate");
        }finally{Files.deleteIfExists(path);}
        System.out.println("PASS: fixed capture limit, sound detection, WAV finalization");
    }
}
