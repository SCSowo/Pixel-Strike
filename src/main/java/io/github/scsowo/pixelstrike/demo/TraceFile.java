package io.github.scsowo.pixelstrike.demo;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.concurrent.*;
import java.util.zip.GZIPOutputStream;

/** Bounded queue. Only immutable strings cross the server/IO thread boundary. */
final class TraceFile {
    private final BlockingQueue<String> lines=new ArrayBlockingQueue<>(4096);
    private final Thread writer;
    private volatile boolean closed;
    private volatile IOException error;
    private long skipped;
    TraceFile(Path file) {
        writer=new Thread(()->write(file),"PixelStrike recording");
        writer.setDaemon(true);
        writer.start();
    }
    void offer(String line) {
        if(closed || error!=null || !lines.offer(line)) skipped++;
    }
    IOException error() {return error;}
    long skipped() {return skipped;}
    void finish() {closed=true;}
    boolean done() {return !writer.isAlive();}
    void await() throws InterruptedException {writer.join(5000);}
    private void write(Path file) {
        try {
            Files.createDirectories(file.getParent());
            try(var out=new BufferedWriter(new OutputStreamWriter(new GZIPOutputStream(
                    Files.newOutputStream(file,StandardOpenOption.CREATE_NEW),32768,true),StandardCharsets.UTF_8))) {
                long flush=System.nanoTime();
                while(!closed || !lines.isEmpty()) {
                    var line=lines.poll(250,TimeUnit.MILLISECONDS);
                    if(line!=null) {out.write(line);out.newLine();}
                    if(System.nanoTime()-flush>1_000_000_000L) {out.flush();flush=System.nanoTime();}
                }
                out.write("{\"type\":\"end\",\"skipped\":"+skipped+"}\n");
            }
        } catch(IOException e) {error=e;}
        catch(InterruptedException e) {Thread.currentThread().interrupt();error=new IOException(e);}
    }
}
