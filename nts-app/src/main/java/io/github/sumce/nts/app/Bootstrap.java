package io.github.sumce.nts.app;

import java.io.*;
import java.lang.reflect.InvocationTargetException;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import java.util.jar.JarFile;

/** Selects matching JavaFX jars without merging native libraries from different CPUs. */
public final class Bootstrap {
    private Bootstrap() {}

    static String platform(String osName, String architecture) {
        String os = osName.toLowerCase(Locale.ROOT);
        String arch = architecture.toLowerCase(Locale.ROOT);
        boolean x64 = arch.equals("amd64") || arch.equals("x86_64");
        boolean arm64 = arch.equals("aarch64") || arch.equals("arm64");
        if (os.contains("mac") && (x64 || arm64)) return arm64 ? "mac-aarch64" : "mac";
        if (os.contains("linux") && (x64 || arm64)) return arm64 ? "linux-aarch64" : "linux";
        if (os.startsWith("windows") && x64) return "win";
        throw new IllegalStateException("Unsupported JavaFX platform: " + osName + " / " + architecture);
    }

    public static void main(String[] args) throws Exception {
        String classifier = platform(System.getProperty("os.name"), System.getProperty("os.arch"));
        URL self = Bootstrap.class.getProtectionDomain().getCodeSource().getLocation();
        // Extract only three known resources into a private, fresh directory. No archive paths are trusted.
        Path dir = Files.createTempDirectory("nts-javafx-");
        dir.toFile().deleteOnExit();
        List<URL> urls = new ArrayList<>();
        urls.add(self);
        for (String module : List.of("base", "graphics", "controls")) {
            String name = "javafx-" + module + "-" + classifier + ".jar";
            Path target = dir.resolve(name);
            target.toFile().deleteOnExit();
            try (InputStream in = Bootstrap.class.getResourceAsStream("/platform/" + name)) {
                if (in == null) throw new IOException("Missing embedded JavaFX library: " + name);
                Files.copy(in, target);
            }
            try (JarFile jar = new JarFile(target.toFile())) {
                if (jar.size() == 0) throw new IOException("Empty JavaFX archive: " + name);
            }
            urls.add(target.toUri().toURL());
        }
        // Load application and JavaFX together; the application/system loader cannot see child dependencies.
        var loader = new URLClassLoader(urls.toArray(URL[]::new), ClassLoader.getPlatformClassLoader());
        Thread.currentThread().setContextClassLoader(loader);
        if (args.length == 1 && args[0].equals("--verify-runtime")) {
            try (loader) {
                Class.forName("javafx.application.Application", false, loader);
                Class.forName("javafx.scene.control.Button", false, loader);
                Class.forName("io.github.sumce.nts.app.LauncherApp", false, loader);
                String nativeName = classifier.startsWith("mac") ? "libglass.dylib" :
                        classifier.equals("win") ? "glass.dll" : "libglass.so";
                if (loader.getResource(nativeName) == null) throw new IOException("Missing native library: " + nativeName);
                System.out.println("Embedded runtime verified: " + classifier);
            }
            return;
        }
        try {
            Class<?> app = Class.forName("io.github.sumce.nts.app.LauncherApp", true, loader);
            app.getMethod("main", String[].class).invoke(null, (Object) args);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof Exception ex) throw ex;
            if (cause instanceof Error err) throw err;
            throw e;
        }
        // Keep the loader alive for the lifetime of the JavaFX application.
    }
}
