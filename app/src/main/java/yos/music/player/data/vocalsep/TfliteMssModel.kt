package yos.music.player.data.vocalsep

import org.tensorflow.lite.Interpreter
import java.io.Closeable
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.atomic.AtomicBoolean

/**
 * TFLite 实现的 [MssModel]：把平面频谱与 28 路状态搬进解释器，再把结果搬回来。
 *
 * 张量契约见 [MssModel] 的注释。所有 ByteBuffer 都是直接缓冲（direct），
 * 并在构造时预分配 FloatBuffer 视图与输入/输出容器，热路径零堆分配。
 *
 * 若挂载了硬件加速 [delegate]（GPU / NNAPI），[close] 保证先关 [interpreter]
 * 再关 [delegate]（TFLite 生命周期硬约束）。
 */
class TfliteMssModel(
    private val interpreter: Interpreter,
    private val delegate: Closeable? = null,
    override val backend: VocalSepBackend = VocalSepBackend.CPU_XNNPACK,
) : MssModel {

    companion object {
        /** 输入频谱元素数：8 帧 × 4 平面 × 1024 bin。 */
        const val SPECTRUM_IN_SIZE = 8 * 4 * 1024

        /** 输出频谱元素数：8 帧 × 16 平面 × 1024 bin。 */
        const val SPECTRUM_OUT_SIZE = 8 * 16 * 1024
    }

    private val closed = AtomicBoolean(false)

    private val spectrumInBuf: ByteBuffer =
        ByteBuffer.allocateDirect(SPECTRUM_IN_SIZE * 4).order(ByteOrder.nativeOrder())
    private val spectrumInFloat: FloatBuffer = spectrumInBuf.asFloatBuffer()

    private val spectrumOutBuf: ByteBuffer =
        ByteBuffer.allocateDirect(SPECTRUM_OUT_SIZE * 4).order(ByteOrder.nativeOrder())
    private val spectrumOutFloat: FloatBuffer = spectrumOutBuf.asFloatBuffer()

    private val stateIn: Array<ByteBuffer>
    private val stateInFloat: Array<FloatBuffer>
    private val stateOut: Array<ByteBuffer>
    private val stateOutFloat: Array<FloatBuffer>

    private val inputs: Array<Any?>
    private val outputs: HashMap<Int, Any>

    override val stateSizes: IntArray

    init {
        // 状态路数与形状**从解释器动态读**，绝不硬编码：模型换了形状就得跟着走
        val count = interpreter.inputTensorCount - 1
        stateSizes = IntArray(count)
        stateIn = Array(count) { i ->
            val shape = interpreter.getInputTensor(i + 1).shape()
            var size = 1
            for (d in shape) size *= d
            stateSizes[i] = size
            ByteBuffer.allocateDirect(size * 4).order(ByteOrder.nativeOrder())
        }
        stateInFloat = Array(count) { i -> stateIn[i].asFloatBuffer() }
        stateOut = Array(count) { i ->
            ByteBuffer.allocateDirect(stateSizes[i] * 4).order(ByteOrder.nativeOrder())
        }
        stateOutFloat = Array(count) { i -> stateOut[i].asFloatBuffer() }

        inputs = arrayOfNulls(count + 1)
        inputs[0] = spectrumInBuf
        for (i in 0 until count) inputs[i + 1] = stateIn[i]

        outputs = HashMap(count + 1)
        outputs[0] = spectrumOutBuf
        for (i in 0 until count) outputs[i + 1] = stateOut[i]
    }

    override fun run(spectrumIn: FloatArray, states: Array<FloatArray>, spectrumOut: FloatArray) {
        spectrumInFloat.clear()
        spectrumInFloat.put(spectrumIn, 0, SPECTRUM_IN_SIZE)
        spectrumInBuf.rewind()

        for (i in states.indices) {
            val len = minOf(states[i].size, stateSizes[i])
            stateInFloat[i].clear()
            stateInFloat[i].put(states[i], 0, len)
            stateIn[i].rewind()
        }

        spectrumOutBuf.clear()
        for (i in states.indices) stateOut[i].clear()

        interpreter.runForMultipleInputsOutputs(inputs, outputs)

        spectrumOutFloat.rewind()
        spectrumOutFloat.get(spectrumOut, 0, SPECTRUM_OUT_SIZE)

        // 28 路状态逐块原地回灌
        for (i in states.indices) {
            val len = minOf(states[i].size, stateSizes[i])
            stateOutFloat[i].rewind()
            stateOutFloat[i].get(states[i], 0, len)
        }
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        // 必须先关闭 Interpreter 再关闭 Delegate，否则底层 GPU/NNAPI 上下文可能悬空崩溃
        runCatching { interpreter.close() }
        runCatching { delegate?.close() }
    }
}
