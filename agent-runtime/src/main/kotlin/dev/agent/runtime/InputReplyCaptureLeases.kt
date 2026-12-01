package dev.agent.runtime

/** Overlapping cancellation/finally blocks must not reveal overlays while another capture owns them. */
class InputReplyCaptureLeases {
  private var next = 0L
  private val owners = mutableSetOf<Long>()
  @get:Synchronized val active: Boolean get() = owners.isNotEmpty()
  @Synchronized fun acquire(): Long = (++next).also { owners.add(it) }
  @Synchronized fun release(owner: Long) { owners.remove(owner) }
}
