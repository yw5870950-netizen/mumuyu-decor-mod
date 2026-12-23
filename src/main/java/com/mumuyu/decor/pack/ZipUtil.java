package com.mumuyu.decor.pack;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.*;
import java.util.Enumeration;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public final class ZipUtil {
    private ZipUtil() {}

    public static void extract(Path zipPath, Path dest) throws IOException {
        if (Files.isDirectory(dest)) deleteRecursively(dest);
        Files.createDirectories(dest);
        Path destAbs = dest.toAbsolutePath().normalize();
        try (ZipFile zip = new ZipFile(zipPath.toFile())) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            long total = 0;
            int count = 0;
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if (entry.isDirectory()) continue;
                if (++count > 4096) throw new IOException("条目过多");
                total += entry.getSize();
                if (total > 256L * 1024 * 1024) throw new IOException("解压总大小超限");
                Path out = destAbs.resolve(entry.getName()).normalize();
                if (!out.startsWith(destAbs)) throw new IOException("路径穿越: " + entry.getName());
                Files.createDirectories(out.getParent());
                try (InputStream in = zip.getInputStream(entry)) {
                    Files.copy(in, out, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }

    private static void deleteRecursively(Path dir) throws IOException {
        if (!Files.exists(dir)) return;
        try (var s = Files.walk(dir)) {
            s.sorted(java.util.Comparator.reverseOrder()).forEach(p -> { try { Files.deleteIfExists(p); } catch (IOException ignored) {} });
        }
    }
}
