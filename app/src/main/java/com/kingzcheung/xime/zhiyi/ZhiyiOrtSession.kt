package com.kingzcheung.xime.zhiyi

import java.io.Closeable

/**
 * 通过原生 ORT C API 运行知意 Laya ONNX 模型的轻量会话包装。
 *
 * 绕开 `onnxruntime-android` Java `OrtSession.run()` 对 `numInputs` 的前置校验
 * （知意 Laya 模型将输入声明为 overridable initializers，Java 侧 `getNumInputs()` 返回 0，
 * 但原生 `OrtApi->Run` 可直接按名称喂入全部输入）。
 */
internal class ZhiyiOrtSession private constructor(
    private var handle: Long,
    val outputNames: Set<String>,
) : Closeable {

    sealed class InputTensor(val type: Int, val shape: LongArray) {
        class Float32(val data: FloatArray, shape: LongArray) : InputTensor(TYPE_FLOAT, shape)
        class Int64(val data: LongArray, shape: LongArray) : InputTensor(TYPE_INT64, shape)
        class Bool(val data: BooleanArray, shape: LongArray) : InputTensor(TYPE_BOOL, shape)
    }

    class OutputTensor(
        val shape: LongArray,
        val floats: FloatArray?,
        val bools: BooleanArray?,
    )

    fun run(inputs: Map<String, InputTensor>, requestedOutputs: Collection<String>): Map<String, OutputTensor> {
        check(handle != 0L) { "ZhiyiOrtSession is closed" }
        val nIn = inputs.size
        val inNames = Array(nIn) { "" }
        val inTypes = IntArray(nIn)
        val inShapes = Array(nIn) { LongArray(0) }
        val inFloats = arrayOfNulls<FloatArray>(nIn)
        val inLongs = arrayOfNulls<LongArray>(nIn)
        val inBools = arrayOfNulls<BooleanArray>(nIn)

        var idx = 0
        for ((name, tensor) in inputs) {
            inNames[idx] = name
            inTypes[idx] = tensor.type
            inShapes[idx] = tensor.shape
            when (tensor) {
                is InputTensor.Float32 -> inFloats[idx] = tensor.data
                is InputTensor.Int64 -> inLongs[idx] = tensor.data
                is InputTensor.Bool -> inBools[idx] = tensor.data
            }
            idx++
        }

        val outNames = requestedOutputs.toTypedArray()
        val nOut = outNames.size
        val outTypes = IntArray(nOut)
        val outShapes = arrayOfNulls<LongArray>(nOut)
        val outFloats = arrayOfNulls<FloatArray>(nOut)
        val outBools = arrayOfNulls<BooleanArray>(nOut)

        val ok = nativeRun(
            handle,
            inNames, inTypes, inShapes, inFloats, inLongs, inBools,
            outNames, outTypes, outShapes, outFloats, outBools,
        )
        check(ok) { "ZhiyiOrtSession.nativeRun failed" }

        val out = HashMap<String, OutputTensor>(nOut * 2)
        for (i in 0 until nOut) {
            out[outNames[i]] = OutputTensor(
                shape = outShapes[i] ?: LongArray(0),
                floats = outFloats[i],
                bools = outBools[i],
            )
        }
        return out
    }

    override fun close() {
        val h = handle
        if (h != 0L) {
            handle = 0L
            nativeRelease(h)
        }
    }

    private external fun nativeCreate(modelPath: String, threads: Int): Long
    private external fun nativeRelease(handle: Long)
    private external fun nativeGetOutputNames(handle: Long): Array<String>
    private external fun nativeRun(
        handle: Long,
        inNames: Array<String>,
        inTypes: IntArray,
        inShapes: Array<LongArray>,
        inFloats: Array<FloatArray?>,
        inLongs: Array<LongArray?>,
        inBools: Array<BooleanArray?>,
        outNames: Array<String>,
        outTypes: IntArray,
        outShapes: Array<LongArray?>,
        outFloats: Array<FloatArray?>,
        outBools: Array<BooleanArray?>,
    ): Boolean

    companion object {
        private const val TYPE_FLOAT = 0
        private const val TYPE_INT64 = 1
        private const val TYPE_BOOL = 2

        fun open(modelPath: String, threads: Int): ZhiyiOrtSession? {
            val probe = ZhiyiOrtSession(0L, emptySet())
            val h = probe.nativeCreate(modelPath, threads)
            if (h == 0L) return null
            val outs = probe.nativeGetOutputNames(h).toCollection(LinkedHashSet())
            return ZhiyiOrtSession(h, outs)
        }
    }
}
