package com.ergonomics.data

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 会话存储的唯一契约。
 *
 * 环形采样（腰托坐姿帧、坐垫压力快照）使用 [add] / [recent] / [today] / [clear]。
 * 按 id 归档的监测会话（步态 MonitoringSession）使用 [save] / [loadAll] / [delete]，
 * 构造时传入 [InMemoryStore.idOf]。[save] 就是 [add]，超限时丢掉最旧的一条。
 *
 * [schemaVersion] 是这条存储记录的版本。当前实现只写入版本 1，读取端据此拒绝未知布局。
 */
interface ISessionStore<T> {
    val schemaVersion: Int

    suspend fun add(item: T)

    suspend fun save(item: T) {
        add(item)
    }

    suspend fun today(): List<T>
    suspend fun recent(count: Int): List<T>

    suspend fun loadAll(): List<T> = recent(Int.MAX_VALUE)

    suspend fun count(): Int
    suspend fun clear()

    /** 删掉 [idOf] 等于 [id] 的记录。没有 id 提取器、或没有命中时返回 false。 */
    suspend fun delete(id: String): Boolean
}

/**
 * 通用环形缓冲区。BLE 回调与 UI 采集共用一把 [Mutex]。
 *
 * 下游工程里的 `InMemorySessionStore` 与这个类是同一个类型，见 [InMemorySessionStore]。
 */
class InMemoryStore<T>(
    private val maxSize: Int = 70000,
    private val idOf: (T) -> String? = { null }
) : ISessionStore<T> {
    private val buffer = ArrayDeque<Entry<T>>(maxSize.coerceAtLeast(0))
    private val mutex = Mutex()

    private data class Entry<T>(val timestamp: Long, val item: T)

    override val schemaVersion: Int = SESSION_SCHEMA_VERSION

    override suspend fun add(item: T) = mutex.withLock {
        if (maxSize <= 0) return@withLock
        val ts = currentTimeMs()
        if (buffer.size >= maxSize) buffer.removeFirst()
        buffer.addLast(Entry(ts, item))
    }

    override suspend fun today(): List<T> = mutex.withLock {
        val dayStart = todayStartMs()
        buffer.filter { it.timestamp >= dayStart }.map { it.item }
    }

    override suspend fun recent(count: Int): List<T> = mutex.withLock {
        if (count <= 0) emptyList() else buffer.takeLast(count).map { it.item }
    }

    override suspend fun count(): Int = mutex.withLock { buffer.size }

    override suspend fun clear() = mutex.withLock { buffer.clear() }

    override suspend fun delete(id: String): Boolean = mutex.withLock {
        var removed = false
        val kept = ArrayDeque<Entry<T>>()
        for (entry in buffer) {
            if (idOf(entry.item) == id) {
                removed = true
            } else {
                kept.addLast(entry)
            }
        }
        if (removed) {
            buffer.clear()
            for (entry in kept) buffer.addLast(entry)
        }
        removed
    }

    private fun todayStartMs(): Long {
        val now = currentTimeMs()
        return now - (now % 86_400_000L)
    }

    companion object {
        const val SESSION_SCHEMA_VERSION = 1

        fun currentTimeMs(): Long = kotlinx.datetime.Clock.System.now().toEpochMilliseconds()
    }
}

typealias InMemorySessionStore<T> = InMemoryStore<T>
