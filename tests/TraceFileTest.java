package io.github.scsowo.pixelstrike.demo;

import java.nio.file.*;
import java.util.zip.GZIPInputStream;
import java.io.*;
import java.nio.charset.StandardCharsets;

public class TraceFileTest {
    public static void main(String[] args) throws Exception {
        Path file=Files.createTempDirectory(Path.of("build"),"trace-test-").resolve("sample.jsonl.gz");
        var f=new TraceFile(file);
        f.offer("{\"type\":\"header\",\"version\":1,\"slot\":1,\"solo\":false}");
        for(int i=0;i<3000;i++) f.offer("{\"type\":\"frame\",\"player\":1,\"round\":1,\"phase\":\"LIVE\",\"team\":\"T\",\"tick\":"+i+",\"pos\":[0,0,0],\"yaw\":0,\"pitch\":0,\"seen\":[]}");
        f.offer("{\"type\":\"result\",\"round\":1,\"value\":\"TIME\"}");
        f.finish();f.await();
        assert f.done() && f.error()==null && f.skipped()==0;
        try(var in=new BufferedReader(new InputStreamReader(new GZIPInputStream(Files.newInputStream(file)),StandardCharsets.UTF_8))) {
            assert in.readLine().contains("header");
            for(int i=0;i<3000;i++) assert in.readLine().contains("\"tick\":"+i+",");
            assert in.readLine().contains("result");
            assert in.readLine().equals("{\"type\":\"end\",\"skipped\":0}");
            assert in.readLine()==null;
        }
        var duplicate=new TraceFile(file);
        duplicate.finish();duplicate.await();
        assert duplicate.error() instanceof FileAlreadyExistsException;
        System.out.println(file);
    }
}
