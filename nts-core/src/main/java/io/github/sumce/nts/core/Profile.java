package io.github.sumce.nts.core;

public record Profile(String javaPath, String javaSha256, String jarPath, String jarSha256,
                      int minMiB, int maxMiB, String gc, boolean utf8, String theme) {
    public Profile {
        if (javaPath == null || javaPath.isBlank() || jarPath == null || jarPath.isBlank())
            throw new IllegalArgumentException("Select Java and application JAR.");
        javaSha256 = Integrity.normalize(javaSha256);
        jarSha256 = Integrity.normalize(jarSha256);
        if (minMiB < 128 || maxMiB < minMiB || maxMiB > 65536)
            throw new IllegalArgumentException("Heap must be within 128–65536 MiB; initial ≤ maximum.");
        if (!java.util.Set.of("G1GC", "ZGC", "ParallelGC").contains(gc))
            throw new IllegalArgumentException("Unsupported garbage collector.");
        if (!java.util.Set.of("light", "dark").contains(theme))
            throw new IllegalArgumentException("Unsupported theme.");
    }
}
