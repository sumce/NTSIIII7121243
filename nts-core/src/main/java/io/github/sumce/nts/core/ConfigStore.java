package io.github.sumce.nts.core;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.*;
import java.nio.file.*;

public final class ConfigStore {
    private final Path path;
    private final ObjectMapper json = new ObjectMapper();
    public ConfigStore(Path path) { this.path = path.toAbsolutePath().normalize(); }
    public Profile load() throws IOException {
        try (var in = Files.newInputStream(path)) {
            byte[] bytes = in.readNBytes(65537);
            if (bytes.length > 65536) throw new IOException("Profile exceeds 64 KiB.");
            return json.readValue(bytes, Profile.class);
        }
    }
    public void save(Profile profile) throws IOException {
        Files.createDirectories(path.getParent());
        Path tmp = Files.createTempFile(path.getParent(), ".nts-", ".tmp");
        try {
            json.writerWithDefaultPrettyPrinter().writeValue(tmp.toFile(), profile);
            // Fail closed if atomic replacement is unsupported.
            Files.move(tmp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(tmp); }
    }
}
