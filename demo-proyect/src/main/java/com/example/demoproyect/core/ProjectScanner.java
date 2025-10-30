package com.example.demoproyect.core;

import com.example.demoproyect.core.model.ScanResult;
import com.example.demoproyect.core.model.SourceClass;
import com.github.javaparser.JavaParser;
import com.github.javaparser.ParserConfiguration;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;


import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Collectors;


public class ProjectScanner {
    private final Path projectDir;
    private final String basePackage;
    private final List<Path> sourceRoots;
    private final JavaParser parser;


    public ProjectScanner(Path projectDir, String basePackage, List<Path> sourceRoots) {
        this.projectDir = projectDir;
        this.basePackage = basePackage;
        this.sourceRoots = sourceRoots;

        ParserConfiguration cfg = new ParserConfiguration()
                .setLanguageLevel(ParserConfiguration.LanguageLevel.JAVA_17)
                .setAttributeComments(false);
        this.parser = new JavaParser(cfg);
    }

    // Constructor simple (usa <projectDir>/src/main/java)
    public ProjectScanner(Path projectDir, String basePackage) {
        this(projectDir, basePackage, List.of(projectDir.resolve("src/main/java")));
    }

    public ScanResult scan() throws IOException {
        List<SourceClass> classes = new ArrayList<>();
        for (Path srcRoot : sourceRoots) {
            if (!Files.isDirectory(srcRoot)) continue;
            Files.walk(srcRoot)
                    .filter(p -> p.toString().endsWith(".java"))
                    // evita parsear target/build por accidente
                    .filter(p -> !p.toString().contains(FileSystems.getDefault().getSeparator() + "target" + FileSystems.getDefault().getSeparator()))
                    .forEach(p -> {
                        try {
                            CompilationUnit cu = parser.parse(p).getResult()
                                    .orElseThrow(() -> new RuntimeException("No se pudo parsear: " + p));
                            Optional<ClassOrInterfaceDeclaration> coid = cu.findFirst(ClassOrInterfaceDeclaration.class);
                            if (coid.isEmpty()) return;

                            String pkg = cu.getPackageDeclaration().map(pd -> pd.getNameAsString()).orElse("");
                            String name = coid.get().getNameAsString();
                            List<String> annotations = coid.get().getAnnotations()
                                    .stream().map(a -> a.getNameAsString()).collect(Collectors.toList());
                            Set<String> imports = cu.getImports()
                                    .stream().map(i -> i.getNameAsString()).collect(Collectors.toSet());

                            classes.add(new SourceClass(p, pkg, name, annotations, imports));
                        } catch (Exception e) {
                            throw new RuntimeException(e);
                        }
                    });
        }
        if (classes.isEmpty()) {
            throw new IllegalStateException("No se encontraron clases .java en: " + sourceRoots);
        }
        return new ScanResult(basePackage, classes);
    }
}
