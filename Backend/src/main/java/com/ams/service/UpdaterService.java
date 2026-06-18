package com.ams.service;

import com.ams.model.AppUpdate;
import com.ams.repository.AppUpdateRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.*;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.*;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

@Service
@RequiredArgsConstructor
public class UpdaterService {

    private final AppUpdateRepository repo;
    private final SettingService settings;
    private final ObjectMapper mapper;

    public List<AppUpdate> history() { return repo.findAllByOrderByInstalledAtDesc(); }

    public Map<String, Object> fetchRemoteManifest() throws Exception {
        String url = settings.get("update_manifest_url", "");
        if (url.isBlank()) return Map.of();
        HttpResponse<String> resp = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build()
                .send(HttpRequest.newBuilder().uri(URI.create(url)).GET().timeout(Duration.ofSeconds(15)).build(),
                        HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() < 200 || resp.statusCode() >= 300) throw new RuntimeException("Unable to load remote update manifest.");
        Map<String, Object> manifest = mapper.readValue(resp.body(), new TypeReference<>() {});
        if (manifest == null) throw new RuntimeException("Remote manifest is not valid JSON.");
        return manifest;
    }

    @Transactional
    public Map<String, Object> applyZip(InputStream zipStream, String source) throws Exception {
        Path tmp = Files.createTempDirectory("ams-update-");
        try {
            extractZip(zipStream, tmp);
            Path manifestPath = tmp.resolve("manifest.json");
            if (!Files.exists(manifestPath)) throw new RuntimeException("Update package is missing manifest.json.");
            Map<String, Object> manifest = mapper.readValue(manifestPath.toFile(), new TypeReference<>() {});
            if (manifest == null || !manifest.containsKey("version")) throw new RuntimeException("Update manifest is invalid.");

            manifest = enrichManifest(tmp, manifest);
            applyFiles(tmp);
            applySql(tmp);
            recordInstall(manifest, source);
            return manifest;
        } finally {
            deleteDir(tmp);
        }
    }

    @Transactional
    public Map<String, Object> applyRemote(String url, String sha256) throws Exception {
        Path tmp = Files.createTempFile("ams-remote-", ".zip");
        try {
            HttpResponse<Path> resp = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build()
                    .send(HttpRequest.newBuilder().uri(URI.create(url)).GET().timeout(Duration.ofSeconds(60)).build(),
                            HttpResponse.BodyHandlers.ofFile(tmp));
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) throw new RuntimeException("Failed to download remote update.");
            if (sha256 != null && !sha256.isBlank()) {
                String actual = sha256Hex(Files.readAllBytes(tmp));
                if (!actual.equals(sha256)) throw new RuntimeException("Remote update checksum verification failed.");
            }
            return applyZip(Files.newInputStream(tmp), "remote");
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    private void extractZip(InputStream in, Path dest) throws Exception {
        try (ZipInputStream zis = new ZipInputStream(in)) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                Path target = dest.resolve(entry.getName()).normalize();
                if (!target.startsWith(dest)) continue;
                if (entry.isDirectory()) { Files.createDirectories(target); }
                else { Files.createDirectories(target.getParent()); Files.copy(zis, target, StandardCopyOption.REPLACE_EXISTING); }
                zis.closeEntry();
            }
        }
    }

    private Map<String, Object> enrichManifest(Path root, Map<String, Object> manifest) throws Exception {
        Map<String, Object> m = new LinkedHashMap<>(manifest);
        Path notes = root.resolve("RELEASE_NOTES.txt");
        if (Files.exists(notes)) m.put("release_notes", Files.readString(notes).trim());
        Path docJson = root.resolve("documentation/update.json");
        if (Files.exists(docJson)) {
            Map<String, Object> doc = mapper.readValue(docJson.toFile(), new TypeReference<>() {});
            m.put("documentation", doc);
        }
        Path filesDir = root.resolve("files");
        if (Files.isDirectory(filesDir)) {
            List<String> fileList = new ArrayList<>();
            Files.walk(filesDir).filter(Files::isRegularFile).forEach(p -> fileList.add(filesDir.relativize(p).toString().replace("\\", "/")));
            Collections.sort(fileList);
            m.put("included_files", fileList);
        }
        m.put("includes_database_migration", Files.exists(root.resolve("database/update.sql")));
        return m;
    }

    private void applyFiles(Path root) throws Exception {
        Path filesDir = root.resolve("files");
        if (!Files.isDirectory(filesDir)) return;
        Path appRoot = Path.of(System.getProperty("user.dir"));
        Files.walk(filesDir).filter(Files::isRegularFile).forEach(src -> {
            String rel = filesDir.relativize(src).toString().replace("\\", "/");
            if (rel.equals("config/config.properties") || rel.startsWith("storage/") || rel.startsWith(".git/")) return;
            try {
                Path dest = appRoot.resolve(rel);
                Files.createDirectories(dest.getParent());
                Files.copy(src, dest, StandardCopyOption.REPLACE_EXISTING);
            } catch (Exception e) { throw new RuntimeException("Failed to copy " + rel + ": " + e.getMessage()); }
        });
    }

    private void applySql(Path root) {
        // SQL migrations are handled via Flyway or manual JDBC in a full deployment.
        // For now we log the presence of the SQL file.
        Path sql = root.resolve("database/update.sql");
        if (Files.exists(sql)) {
            System.out.println("[AMS Updater] SQL migration present: " + sql);
        }
    }

    private void recordInstall(Map<String, Object> manifest, String source) throws Exception {
        AppUpdate u = new AppUpdate();
        u.setVersion(String.valueOf(manifest.get("version")));
        u.setSource(source);
        u.setManifest(mapper.writeValueAsString(manifest));
        u.setStatus("installed");
        u.setInstalledAt(LocalDateTime.now());
        repo.save(u);
    }

    private void deleteDir(Path dir) throws Exception {
        if (!Files.exists(dir)) return;
        Files.walk(dir).sorted(Comparator.reverseOrder()).forEach(p -> { try { Files.delete(p); } catch (Exception ignored) {} });
    }

    private String sha256Hex(byte[] data) throws Exception {
        var md = java.security.MessageDigest.getInstance("SHA-256");
        return HexFormat.of().formatHex(md.digest(data));
    }
}
