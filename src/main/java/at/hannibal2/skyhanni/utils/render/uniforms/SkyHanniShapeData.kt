package at.hannibal2.skyhanni.utils.render.uniforms

import at.hannibal2.skyhanni.test.command.ErrorManager
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.renderpearl.api.GpuFormat
import com.mojang.renderpearl.api.buffers.GpuBuffer
import com.mojang.renderpearl.api.commands.RenderPass
import org.lwjgl.system.MemoryUtil
import java.util.Arrays

object SkyHanniShapeData {
    const val UNIFORM_NAME = "SkyHanniShapeData"
    val FORMAT = GpuFormat.RGBA32_FLOAT
    private const val CAPACITY_VEC4S = 65536
    private const val VEC4_FLOATS = 4
    private const val CAPACITY_FLOATS = CAPACITY_VEC4S * VEC4_FLOATS
    private const val BUFFER_BYTES = CAPACITY_FLOATS * Float.SIZE_BYTES

    private val values = FloatArray(CAPACITY_FLOATS)
    private val staging by lazy { MemoryUtil.memAlloc(BUFFER_BYTES) }
    private val buffer by lazy {
        RenderSystem.getDevice().createBuffer(
            { "SkyHanni Shape Data UTB" },
            GpuBuffer.USAGE_UNIFORM_TEXEL_BUFFER or GpuBuffer.USAGE_COPY_DST,
            BUFFER_BYTES.toLong(),
        )
    }
    private var size = 0
    private var uploadedSize = 0
    private var dirty = false
    private var overflowed = false

    fun add(params: FloatArray): Int? {
        require(params.size % VEC4_FLOATS == 0) { "Shape params must be whole vec4s, got ${params.size} floats" }
        if (size + params.size > CAPACITY_FLOATS) {
            reportOverflow(params.size / VEC4_FLOATS)
            return null
        }
        if (!Arrays.equals(values, size, size + params.size, params, 0, params.size)) {
            params.copyInto(values, size)
            dirty = true
        }
        return (size / VEC4_FLOATS).also { size += params.size }
    }

    fun upload() {
        if (!dirty && size <= uploadedSize) return
        val bytes = staging.clear().limit(size * Float.SIZE_BYTES)
        bytes.asFloatBuffer().put(values, 0, size)
        RenderSystem.getDevice().createCommandEncoder().writeToBuffer(buffer.slice(0L, bytes.remaining().toLong()), bytes)
        uploadedSize = maxOf(uploadedSize, size)
        dirty = false
    }

    fun bind(renderPass: RenderPass) {
        if (uploadedSize > 0) renderPass.setUniform(UNIFORM_NAME, buffer)
    }

    fun endFrame() {
        size = 0
        overflowed = false
    }

    private fun reportOverflow(requestedVec4s: Int) {
        if (overflowed) return
        overflowed = true
        ErrorManager.logErrorStateWithData(
            "Some SkyHanni GUI shapes were not drawn",
            "Shape data buffer full",
            "capacity vec4s" to CAPACITY_VEC4S,
            "used vec4s" to size / VEC4_FLOATS,
            "requested vec4s" to requestedVec4s,
        )
    }
}
