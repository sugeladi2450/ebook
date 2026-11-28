package com.example.bookstore.service.agent;

/**
 * 独立验证 BGE embedding 模型能否加载和推理。
 * 不依赖 Spring Boot、不依赖 MySQL，直接 new 一个 TextEmbeddingService。
 */
public class StandaloneEmbeddingTest {
    public static void main(String[] args) {
        TextEmbeddingService service = new TextEmbeddingService("../.models/bge-small-zh-v1.5");
        service.init();

        System.out.println("=== Embedding 维度: " + TextEmbeddingService.DIMENSION + " ===");

        String[] texts = {
            "拆了塑封的书能退吗",
            "塑封图书一旦拆除影响二次销售",
            "今天天气真好"
        };

        double[][] vectors = new double[texts.length][];
        for (int i = 0; i < texts.length; i++) {
            vectors[i] = service.embed(texts[i]);
            System.out.printf("文本 %d: %s%n", i, texts[i]);
            System.out.printf("  向量前 5 维: [%.4f, %.4f, %.4f, %.4f, %.4f]%n",
                vectors[i][0], vectors[i][1], vectors[i][2], vectors[i][3], vectors[i][4]);
        }

        System.out.println("\n=== 余弦相似度 ===");
        for (int i = 0; i < texts.length; i++) {
            for (int j = i + 1; j < texts.length; j++) {
                double sim = service.cosineSimilarity(vectors[i], vectors[j]);
                System.out.printf("\"%s\" vs \"%s\" = %.4f%n", texts[i], texts[j], sim);
            }
        }

        service.close();
        System.out.println("\n=== BGE 模型验证通过 ===");
    }
}
