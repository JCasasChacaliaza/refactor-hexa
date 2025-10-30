package com.example.demoproyect.core.model;

import java.util.List;

public record ScanResult(
        String basePackage,
        List<SourceClass> classes
) {}
