package com.example.demoproyect.core.model;

public record Classification(
        SourceClass src,
        TargetLayer layer,
        String reason
) {}
