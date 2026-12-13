package io.github.sumce.nts.core;

import java.io.*;
import java.nio.file.*;
import java.util.*;

public final class Launcher {
    private Launcher() {}
    public static Path checkedFile(String text) throws IOException {
        Path p = Path.of(text);
        if (!p.isAbsolute()) throw new IOException("An absolute path is required.");
        p = p.toRealPath();
        if (!Files.isRegularFile(p)) throw new IOException("Not a regular file: " + p);
        return p;
    }
    public static List<String> command(Profile p, Path java, Path jar) {
        var args = new ArrayList<String>();
        args.add(java.toString());
        args.add("-Xms" + p.minMiB() + "m");
        args.add("-Xmx" + p.maxMiB() + "m");
        args.add("-XX:+Use" + p.gc());
        if (p.utf8()) args.add("-Dfile.encoding=UTF-8");
        args.add("-jar"); args.add(jar.toString());
        return List.copyOf(args);
    }
    public static Process start(Profile p) throws IOException {
        Path java = checkedFile(p.javaPath()), jar = checkedFile(p.jarPath());
        if (!Files.isExecutable(java) || !Set.of("java", "java.exe").contains(java.getFileName().toString().toLowerCase(Locale.ROOT)))
            throw new IOException("Select an executable named java or java.exe from a trusted JDK.");
        if (!jar.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar"))
            throw new IOException("Select a JAR file.");
        Integrity.requireMatch(java, p.javaSha256());
        Integrity.requireMatch(jar, p.jarSha256());
        var pb = new ProcessBuilder(command(p, java, jar));
        pb.directory(jar.getParent().toFile());
        pb.redirectErrorStream(true);
        for (String key : List.of("JAVA_TOOL_OPTIONS", "_JAVA_OPTIONS", "JDK_JAVA_OPTIONS", "CLASSPATH", "LD_PRELOAD", "LD_LIBRARY_PATH", "DYLD_INSERT_LIBRARIES", "DYLD_LIBRARY_PATH"))
            pb.environment().remove(key);
        return pb.start();
    }
}
