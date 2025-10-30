package com.example.demoproyect.core;

import com.example.demoproyect.core.model.Classification;
import com.example.demoproyect.core.model.ScanResult;

import java.util.List;

public interface  Classifier {
    List<Classification> classify(ScanResult scan) throws Exception;
}
