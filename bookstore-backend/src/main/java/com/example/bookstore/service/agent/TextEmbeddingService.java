package com.example.bookstore.service.agent;

import ai.djl.inference.Predictor;
import ai.djl.huggingface.translator.TextEmbeddingTranslatorFactory;
import ai.djl.repository.zoo.Criteria;
import ai.djl.repository.zoo.ZooModel;
import ai.djl.translate.TranslateException;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.nio.file.Paths;

/**
 * 文本向量化服务：基于 HuggingFace 上的 BGE（BAAI General Embedding）神经网络模型，
 * 通过 DJL（Deep Java Library）+ ONNX Runtime 在本地完成推理。
 *
 * 模型：Xenova/bge-small-zh-v1.5（BAAI/bge-small-zh-v1.5 的 ONNX 转换版），
 * 中文向量模型，输出 512 维、L2 归一化向量；点积即余弦相似度。
 * 模型文件已预下载到项目根目录 .models/bge-small-zh-v1.5/ 下。
 */
@Service
public class TextEmbeddingService {
    private static final Logger logger = LoggerFactory.getLogger(TextEmbeddingService.class);

    /** bge-small-zh-v1.5 的输出维度 */
    public static final int DIMENSION = 512;

    /** 模型本地目录（项目根目录下的 .models/bge-small-zh-v1.5，从 bookstore-backend 出发的上一级） */
    private static final String MODEL_DIR =
            Paths.get("..", ".models", "bge-small-zh-v1.5").toAbsolutePath().toUri().toString();

    private ZooModel<String, float[]> model;
    private Predictor<String, float[]> predictor;

    @PostConstruct
    public void init() {
        try {
            Criteria<String, float[]> criteria = Criteria.builder()
                    .setTypes(String.class, float[].class)
                    .optEngine("OnnxRuntime")
                    .optModelUrls(MODEL_DIR)
                    .optTranslatorFactory(new TextEmbeddingTranslatorFactory())
                    .optArgument("includeTokenTypes", "true")
                    .optArgument("normalize", "true")
                    .build();
            model = criteria.loadModel();
            predictor = model.newPredictor();
            logger.info("BGE 向量模型加载完成: {}", MODEL_DIR);
        } catch (Exception e) {
            throw new IllegalStateException("无法加载 BGE 向量模型: " + MODEL_DIR, e);
        }
    }

    /**
     * 将一段文本转为 512 维 BGE 向量。
     */
    public synchronized double[] embed(String text) {
        if (text == null || text.isBlank()) {
            return new double[DIMENSION];
        }
        try {
            float[] vector = predictor.predict(text);
            double[] result = new double[vector.length];
            for (int i = 0; i < vector.length; i++) {
                result[i] = vector[i];
            }
            return result;
        } catch (TranslateException e) {
            throw new IllegalStateException("BGE 向量推理失败", e);
        }
    }

    /**
     * 计算两个向量的余弦相似度。BGE 输出已做 L2 归一化，点积即余弦。
     */
    public double cosineSimilarity(double[] left, double[] right) {
        if (left.length != right.length) {
            throw new IllegalArgumentException("向量维度不一致");
        }
        double dot = 0.0;
        for (int i = 0; i < left.length; i++) {
            dot += left[i] * right[i];
        }
        return dot;
    }

    @PreDestroy
    public void close() {
        if (predictor != null) {
            predictor.close();
        }
        if (model != null) {
            model.close();
        }
    }
}
