package dev.omalauncher.wayland

import java.util.concurrent.atomic.AtomicInteger

internal const val DRM_FORMAT_ARGB8888 = 0x34325241
internal const val DRM_FORMAT_XRGB8888 = 0x34325258
internal const val DRM_FORMAT_MOD_LINEAR = 0L

internal fun shmFormatOf(drmFormat: Int): Int? =
    when (drmFormat) {
        DRM_FORMAT_ARGB8888 -> 0
        DRM_FORMAT_XRGB8888 -> 1
        else -> null
    }

internal fun dmabufMapSize(
    offset: Int,
    stride: Int,
    width: Int,
    height: Int,
): Int? {
    if (width <= 0 || height <= 0 || offset < 0 || stride.toLong() < width.toLong() * 4) return null
    val size = offset.toLong() + stride.toLong() * height
    return size.takeIf { it <= Int.MAX_VALUE }?.toInt()
}

class LinuxDmabuf(
    client: Client,
    id: Int,
    version: Int,
) : Resource(client, id, version) {
    override val iface = "zwp_linux_dmabuf_v1"

    init {
        for (format in if (version >= 4) emptyList() else DMABUF_FORMATS) {
            send(event(0).uint(format))
            if (version >= 3) send(event(1).uint(format).uint((DRM_FORMAT_MOD_LINEAR ushr 32).toInt()).uint(DRM_FORMAT_MOD_LINEAR.toInt()))
        }
    }

    override fun request(
        opcode: Int,
        args: Args,
    ) {
        when (opcode) {
            0 -> destroy()
            1 -> client.register(DmabufParams(client, args.newId(), version))
            2 -> client.register(DmabufFeedback(client, args.newId(), version))
            3 -> client.register(DmabufFeedback(client, args.newId(), version))
        }
    }
}

private val DMABUF_FORMATS = listOf(DRM_FORMAT_ARGB8888, DRM_FORMAT_XRGB8888)

internal fun dmabufFormatTable(): ByteArray =
    littleEndian(16 * DMABUF_FORMATS.size) { DMABUF_FORMATS.forEach { putInt(it).putInt(0).putLong(DRM_FORMAT_MOD_LINEAR) } }

internal fun dmabufTrancheFormats(): ByteArray = littleEndian(2 * DMABUF_FORMATS.size) { DMABUF_FORMATS.indices.forEach { putShort(it.toShort()) } }

private val mainDevice: Long by lazy {
    runCatching { android.system.Os.stat("/dev/dri/renderD128").st_rdev }.getOrDefault((226L shl 8) or 128L)
}

private fun littleEndian(
    size: Int,
    fill: java.nio.ByteBuffer.() -> Unit,
): ByteArray = java.nio.ByteBuffer.allocate(size).order(java.nio.ByteOrder.LITTLE_ENDIAN).apply(fill).array()

class DmabufFeedback(
    client: Client,
    id: Int,
    version: Int,
) : Resource(client, id, version) {
    override val iface = "zwp_linux_dmabuf_feedback_v1"

    init {
        val table = dmabufFormatTable()
        val file = java.io.File.createTempFile("dmabuf-formats", null)
        file.writeBytes(table)
        val fd = Native.openReadOnly(file.path)
        file.delete()
        val device = littleEndian(8) { putLong(mainDevice) }
        if (fd >= 0) send(event(1).fd(fd, close = true).uint(table.size))
        send(event(2).array(device))
        send(event(4).array(device))
        send(event(5).array(dmabufTrancheFormats()))
        send(event(6).uint(0))
        send(event(3))
        send(event(0))
    }

    override fun request(
        opcode: Int,
        args: Args,
    ) {
        if (opcode == 0) destroy()
    }
}

class DmabufParams(
    client: Client,
    id: Int,
    version: Int,
) : Resource(client, id, version) {
    override val iface = "zwp_linux_buffer_params_v1"

    private var fd = -1
    private var offset = 0
    private var stride = 0
    private var modifier = DRM_FORMAT_MOD_LINEAR
    private var used = false

    override fun request(
        opcode: Int,
        args: Args,
    ) {
        when (opcode) {
            0 -> destroy()
            1 -> add(args.fd(), args.uint(), args.uint(), args.uint(), args.uint(), args.uint())
            2 -> {
                args.int()
                args.int()
                args.uint()
                args.uint()
                if (!use()) return
                send(event(1))
            }
            3 -> {
                val newId = args.newId()
                val width = args.int()
                val height = args.int()
                val format = args.uint()
                val flags = args.uint()
                if (!use()) return
                createImmed(newId, width, height, format, flags)
            }
        }
    }

    private fun add(
        planeFd: Int,
        plane: Int,
        planeOffset: Int,
        planeStride: Int,
        modifierHi: Int,
        modifierLo: Int,
    ) {
        when {
            planeFd < 0 -> client.postError(id, INCOMPLETE, "add without an fd")
            used -> {
                Native.close(planeFd)
                client.postError(id, ALREADY_USED, "params already used")
            }
            plane != 0 -> {
                Native.close(planeFd)
                client.postError(id, PLANE_IDX, "only single-plane buffers, not plane $plane")
            }
            fd >= 0 -> {
                Native.close(planeFd)
                client.postError(id, PLANE_SET, "plane 0 already set")
            }
            else -> {
                fd = planeFd
                offset = planeOffset
                stride = planeStride
                modifier = (modifierHi.toLong() shl 32) or (modifierLo.toLong() and 0xffffffffL)
            }
        }
    }

    private fun use(): Boolean {
        if (used) {
            client.postError(id, ALREADY_USED, "params already used")
            return false
        }
        used = true
        if (fd < 0) {
            client.postError(id, INCOMPLETE, "no plane added")
            return false
        }
        return true
    }

    private fun createImmed(
        newId: Int,
        width: Int,
        height: Int,
        drmFormat: Int,
        flags: Int,
    ) {
        val planeFd = fd
        fd = -1
        val format = shmFormatOf(drmFormat)
        val size = dmabufMapSize(offset, stride, width, height)
        val error =
            when {
                format == null -> INVALID_FORMAT to "unsupported format 0x${drmFormat.toString(16)}"
                modifier != DRM_FORMAT_MOD_LINEAR -> INVALID_FORMAT to "unsupported modifier 0x${modifier.toString(16)}"
                flags != 0 -> INVALID_WL_BUFFER to "unsupported flags $flags"
                size == null -> INVALID_DIMENSIONS to "invalid buffer ${width}x$height stride $stride offset $offset"
                else -> null
            }
        if (error != null) {
            Native.close(planeFd)
            return client.postError(id, error.first, error.second)
        }
        val memory = DmabufMemory(planeFd, size!!)
        if (memory.ptr == 0L) {
            memory.unref()
            return client.postError(id, OUT_OF_BOUNDS, "can't map the buffer")
        }
        client.register(MappedBuffer(client, newId, memory, offset, width, height, stride, format!!))
    }

    override fun onDestroy() {
        if (fd >= 0) Native.close(fd)
        fd = -1
    }

    companion object {
        const val ALREADY_USED = 0
        const val PLANE_IDX = 1
        const val PLANE_SET = 2
        const val INCOMPLETE = 3
        const val INVALID_FORMAT = 4
        const val INVALID_DIMENSIONS = 5
        const val OUT_OF_BOUNDS = 6
        const val INVALID_WL_BUFFER = 7
    }
}

class DmabufMemory(
    private val fd: Int,
    private val size: Int,
) : BufferMemory {
    @Volatile
    var ptr = Native.mmap(fd, size)
        private set

    private val refs = AtomicInteger(1)

    override val direct get() = true

    override fun beginRead() {
        synchronized(this) { if (ptr != 0L) Native.dmabufSync(fd, end = false) }
    }

    override fun endRead() {
        synchronized(this) { if (ptr != 0L) Native.dmabufSync(fd, end = true) }
    }

    override fun blit(
        window: Long,
        offset: Int,
        stride: Int,
        width: Int,
        height: Int,
        format: Int,
        x: Int,
        y: Int,
        w: Int,
        h: Int,
        opaque: Boolean,
    ) {
        synchronized(this) {
            if (ptr == 0L || offset + stride.toLong() * height > size) return
            Native.windowBlitBuffer(window, ptr + offset, stride, width, height, format, x, y, w, h, opaque)
        }
    }

    override fun copy(
        offset: Int,
        stride: Int,
        height: Int,
        format: Int,
        store: PixelStore,
        flat: IntArray,
        count: Int,
    ): Boolean =
        synchronized(this) {
            if (ptr == 0L || offset + stride.toLong() * height > size) return false
            Native.dmabufSync(fd, end = false)
            try {
                Native.storeCopy(ptr, offset, stride, format, store.ptr, flat, count) == 0
            } finally {
                Native.dmabufSync(fd, end = true)
            }
        }

    override fun ref() {
        refs.incrementAndGet()
    }

    override fun unref() {
        if (refs.decrementAndGet() == 0) {
            synchronized(this) {
                if (ptr != 0L) Native.munmap(ptr, size)
                ptr = 0
            }
            Native.close(fd)
        }
    }
}
