package io.github.sumce.nts.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.jar.*;
import static org.junit.jupiter.api.Assertions.*;

class CoreTest {
    @TempDir Path dir;
    static final String ZERO = "0".repeat(64);
    Profile profile() { return new Profile(dir.resolve("java").toString(), ZERO, dir.resolve("test.jar").toString(), ZERO, 512, 2048, "G1GC", true, "dark"); }
    @Test void sha256() throws Exception {
        Path p = Files.writeString(dir.resolve("data"), "abc");
        String hash = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
        assertEquals(hash, Integrity.sha256(p));
        Integrity.requireMatch(p, hash);
        assertThrows(java.io.IOException.class, () -> Integrity.requireMatch(p, ZERO));
    }
    @Test void invalidHeapAndHash() {
        assertThrows(IllegalArgumentException.class, () -> new Profile("a", ZERO, "b", ZERO, 2048, 512, "G1GC", true, "dark"));
        assertThrows(IllegalArgumentException.class, () -> Integrity.normalize("abc"));
        assertThrows(IllegalArgumentException.class, () -> new Profile("a", ZERO, "b", ZERO, 512, 1024, "agent", true, "dark"));
    }
    @Test void commandSeparatesArguments() {
        Path jar = dir.resolve("with spaces.jar");
        var args = Launcher.command(profile(), dir.resolve("java"), jar);
        assertEquals(jar.toString(), args.getLast());
        assertEquals("-jar", args.get(args.size()-2));
        assertTrue(args.contains("-Xmx2048m"));
    }
    @Test void rejectsRelativeExecutable() {
        assertThrows(java.io.IOException.class, () -> Launcher.checkedFile("java"));
    }
    @Test void configRoundTrip() throws Exception {
        var store = new ConfigStore(dir.resolve("profile.json"));
        store.save(profile()); assertEquals(profile(), store.load());
        store.save(profile()); assertEquals(profile(), store.load());
    }
    @Test void auditManifestAndClass() throws Exception {
        Path jar = dir.resolve("sample.jar");
        var m = new Manifest(); var a = m.getMainAttributes();
        a.putValue("Manifest-Version", "1.0"); a.putValue("Premain-Class", "Example");
        try (var out = new JarOutputStream(Files.newOutputStream(jar), m)) {
            out.putNextEntry(new JarEntry("Example.class"));
            out.write(new byte[]{(byte)0xca,(byte)0xfe,(byte)0xba,(byte)0xbe,0,0,0,65});
            out.closeEntry();
        }
        var r = JarAudit.inspect(jar);
        assertEquals(1, r.classes()); assertEquals(65, r.maxMajor());
        assertFalse(r.partial()); assertTrue(r.observations().contains("Java agent entry declared"));
    }
}
