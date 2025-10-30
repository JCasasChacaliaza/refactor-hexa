package com.example.demoproyect.core.refactor;

import com.example.demoproyect.core.model.MovePlan;
import com.example.demoproyect.core.model.ScanResult;
import com.github.javaparser.JavaParser;
import com.github.javaparser.ParserConfiguration;
import com.github.javaparser.ast.CompilationUnit;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;

import static com.github.javaparser.ParserConfiguration.LanguageLevel;

public class RefactorEngine {
    private final Path projectDir;
    private final String base;
    private final JavaParser parser;

    public RefactorEngine(Path projectDir, String base) {
        this.projectDir = projectDir;
        this.base = base;
        ParserConfiguration cfg = new ParserConfiguration()
                .setLanguageLevel(LanguageLevel.JAVA_17)
                .setAttributeComments(false);
        this.parser = new JavaParser(cfg);
    }

    public void apply(List<MovePlan> plans, ScanResult scan) {
        Map<Path, MovePlan> byFile = new LinkedHashMap<>();
        for (MovePlan p : plans) {
            byFile.put(p.src().file(), p);
        }
        for (Map.Entry<Path, MovePlan> e : byFile.entrySet()) {
            moveAndRewrite(e.getKey(), e.getValue());
        }

        // ✅ NUEVO: Limpia paquetes vacíos
        Path mainJava = projectDir.resolve("src/main/java");
        Path testJava = projectDir.resolve("src/test/java"); // opcional
        cleanupEmptyPackages(mainJava);
        cleanupEmptyPackages(testJava);
    }

    private void moveAndRewrite(Path file, MovePlan plan) {
        try {
            CompilationUnit cu = parser.parse(file).getResult()
                    .orElseThrow(() -> new RuntimeException("No se pudo parsear: " + file));

            cu.setPackageDeclaration(plan.targetPackage());
            String code = cu.toString();

            Path src = projectDir.resolve("src/main/java");
            Path targetPkgDir = src.resolve(plan.targetPackage().replace('.', '/'));
            Path target = targetPkgDir.resolve(file.getFileName());

            Files.createDirectories(targetPkgDir);
            Files.writeString(target, code, StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);

            // Borra el original
            Files.deleteIfExists(file);

            System.out.println("Movido: " + file + " -> " + target);

            // Limpia la cadena de directorios del origen si quedaron vacíos
            cleanupEmptyAncestors(file.getParent(), src);
        } catch (Exception ex) {
            throw new RuntimeException("Error moviendo " + file + ": " + ex.getMessage(), ex);
        }
    }

    /** Borra directorios vacíos recursivamente bajo root (sin tocar root). */
    private void cleanupEmptyPackages(Path root) {
        if (root == null || !Files.isDirectory(root)) return;
        try (Stream<Path> walk = Files.walk(root)) {
            walk.sorted(Comparator.reverseOrder()) // bottom-up
                    .filter(Files::isDirectory)
                    .filter(dir -> !dir.equals(root))
                    .forEach(dir -> {
                        if (isDirEffectivelyEmpty(dir)) {
                            try {
                                Files.delete(dir);
                                // System.out.println("🧹 Eliminado paquete vacío: " + dir);
                            } catch (IOException ignored) { /* puede fallar si otro proceso bloquea */ }
                        }
                    });
        } catch (IOException ignored) { }
    }

    /** Sube desde 'dir' hasta 'stopAt' borrando directorios si quedan vacíos. */
    private void cleanupEmptyAncestors(Path dir, Path stopAt) {
        if (dir == null || stopAt == null) return;
        Path cur = dir;
        while (cur != null && !cur.equals(stopAt) && cur.startsWith(stopAt)) {
            if (isDirEffectivelyEmpty(cur)) {
                try { Files.delete(cur); } catch (IOException ignored) { }
                cur = cur.getParent();
            } else break;
        }
    }

    /** Considera “vacío” si no hay .java/.kt/.scala, ignorando archivos “basura”. */
    private boolean isDirEffectivelyEmpty(Path dir) {
        if (dir == null || !Files.isDirectory(dir)) return false;
        try (Stream<Path> s = Files.list(dir)) {
            return s.allMatch(p -> {
                if (Files.isDirectory(p)) return isDirEffectivelyEmpty(p);
                String name = p.getFileName().toString().toLowerCase();
                // ignora metadatos comunes; si solo hay estos, se borra el dir
                if (name.equals(".ds_store") || name.equals(".gitkeep") || name.equals("thumbs.db")) return true;
                // si aparece al menos un fuente real, NO es “vacío”
                return !(name.endsWith(".java") || name.endsWith(".kt") || name.endsWith(".scala"));
            });
        } catch (IOException e) {
            return false;
        }
    }
}
