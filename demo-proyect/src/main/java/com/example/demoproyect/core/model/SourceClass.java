package com.example.demoproyect.core.model;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

public record SourceClass(
        Path file,
        String pkg,
        String name,
        List<String> annotations,
        Set<String> imports
) {}
