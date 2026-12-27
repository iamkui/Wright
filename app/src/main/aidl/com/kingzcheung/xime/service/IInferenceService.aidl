package com.kingzcheung.xime.service;

interface IInferenceService {
    /** 加载模型 */
    boolean loadModel(String modelId, String modelPath, String extraPath);
    void unloadModel(String modelId);
    boolean isModelLoaded(String modelId);

    /** 智能联想预测 — 返回交替 [word, score, word, score, ...] */
    List<String> predict(String modelId, String text, int topK);

    /** 手写识别 — 传入原始笔画（points = 扁平 [x0,y0,x1,y1,...]，strokePointCounts = 每笔画点数），
        服务端完成预处理与汉字映射，返回交替 [字, score, 字, score, ...] */
    List<String> recognizeHandwriting(String modelId, in float[] points, in int[] strokePointCounts, int topK);

    /** 语音前处理（AGC 等） */
    byte[] processAudioBytes(in byte[] input, int sampleRate);

    /** 手写模型的原始输出：概率最高的 n 类，不按汉字过滤，返回交替 [字, 类序号, 概率, …]。
        英文从中取字母，日语假名把它当特征比对模板。 */
    List<String> recognizeHandwritingRaw(String modelId, in float[] points, in int[] strokePointCounts, int n);

    /** 知意 Laya 结合上文挑首选：返回按分数降序交替的 [cand, score, ...] */
    List<String> zhiyiChoose(String modelId, String context, in String[] syllables, in String[] candidates);

    /** 知意 Laya 按拼音结合上文生成整句：返回按分数降序交替的 [sentence, score, ...] */
    List<String> zhiyiCompose(String modelId, String context, in String[] unitKinds, in String[] unitTexts, int topK);
}
