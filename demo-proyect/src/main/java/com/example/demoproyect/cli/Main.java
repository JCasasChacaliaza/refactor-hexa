package com.example.demoproyect.cli;


import com.example.demoproyect.core.Classifier;
import com.example.demoproyect.core.ProjectScanner;
import com.example.demoproyect.core.ai.AiClient;
import com.example.demoproyect.core.heuristics.HeuristicClassifier;
import com.example.demoproyect.core.model.Classification;
import com.example.demoproyect.core.model.MovePlan;

import com.example.demoproyect.core.model.ScanResult;
import com.example.demoproyect.core.plan.MovePlanner;
import com.example.demoproyect.core.refactor.RefactorEngine;
import org.eclipse.jgit.api.Git;


import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

public class Main {
    public static void main(String[] args) throws Exception {
        Map<String, String> opts = parseArgs(args);

        Path projectDir = Path.of(required(opts, "--projectDir"));
        String basePackage = required(opts, "--basePackage")
                .trim()
                .replaceAll("\\s+", "")
                .replaceAll("\\.+$", "");

        if (!basePackage.matches("[a-zA-Z_][\\w]*(\\.[a-zA-Z_][\\w]*)*")) {
            throw new IllegalArgumentException("basePackage inválido: " + basePackage);
        }


        boolean apply = "apply".equalsIgnoreCase(opts.getOrDefault("--mode", "dry-run"));
        boolean useAi = opts.containsKey("--ai");

        System.out.println("📦 Escaneando proyecto en: " + projectDir);
        ProjectScanner scanner = new ProjectScanner(projectDir, basePackage);
        ScanResult scan = scanner.scan();

        Classifier classifier = useAi
                ? new AiClient(
                System.getenv("AI_API_URL"),
                System.getenv("AI_API_KEY"),
                System.getenv("AI_MODEL")
        ) : new HeuristicClassifier();

        System.out.println("🤖 Clasificando clases con " + (useAi ? "IA externa" : "heurísticas locales") + "...");
        List<Classification> classified = classifier.classify(scan);

        MovePlanner planner = new MovePlanner(basePackage);
        List<MovePlan> plans = planner.plan(classified);

        System.out.println("\n📋 === PLAN PROPUESTO ===");
        plans.forEach(p -> System.out.println(" - " + p));

        if (!apply) {
            System.out.println("\n💡 Modo dry-run: no se aplicarán cambios.");
            return;
        }

        // Intentar crear rama de seguridad en Git
        try {
            Git git = Git.open(projectDir.toFile());
            String branch = "refactor/hexagonal-" + LocalDateTime.now()
                    .format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmm"));
            git.checkout().setCreateBranch(true).setName(branch).call();
            System.out.println("✅ Rama creada: " + branch);
        } catch (Exception e) {
            System.out.println("(⚠️) No se pudo crear rama git: " + e.getMessage());
        }

        System.out.println("\n🚀 Aplicando refactor...");
        RefactorEngine engine = new RefactorEngine(projectDir, basePackage);
        engine.apply(plans, scan);

        System.out.println("\n✅ Reorganización completa.");
        System.out.println("Revisa tus cambios y ejecuta los tests para validar comportamiento.");
    }

    /**
     * Parsea argumentos tipo --clave valor
     */
    private static Map<String, String> parseArgs(String[] args) {
        Map<String, String> map = new HashMap<>();
        for (int i = 0; i < args.length; i++) {
            String key = args[i];
            if (key.startsWith("--")) {
                if (i + 1 < args.length && !args[i + 1].startsWith("--")) {
                    map.put(key, args[++i]);
                } else {
                    map.put(key, "true");
                }
            }
        }
        return map;
    }

    /**
     * Valida que un argumento obligatorio exista
     */
    private static String required(Map<String, String> map, String key) {
        String val = map.get(key);
        if (val == null || val.isBlank()) {
            throw new IllegalArgumentException("Falta argumento obligatorio: " + key);
        }
        return val;
    }
}
