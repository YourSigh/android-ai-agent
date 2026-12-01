package dev.agent.core

/** Only an explicit, single-target user command is executable. Never parse model output. */
object OpenAppCommand {
  private val chinese = Regex("^(?:(?:请(?:帮我)?|帮我|帮忙|麻烦(?:你)?|给我|(?:能不能|能|可以)(?:帮我)?)[，,\\s]*)?(?:打开|启动|进入)\\s*(.+)$")
  private val english = Regex("^(?:(?:please|can you)\\s+)?(?:open|launch)\\s+(.+)$", RegexOption.IGNORE_CASE)
  fun target(text: String): String? {
    val input = text.trim().trimEnd('。', '！', '!', '？', '?')
    val raw = (chinese.matchEntire(input) ?: english.matchEntire(input))?.groupValues?.get(1) ?: return null
    if (Regex("然后|并且|再|发送|支付|转账|\\s+(?:and|then)\\s+", RegexOption.IGNORE_CASE).containsMatchIn(raw)) return null
    val name = raw.trim().trim('“', '”', '"', '\'', '「', '」').replace(Regex("\\s+(?:app|应用)$", RegexOption.IGNORE_CASE), "")
      .replace(Regex("(?<=[\\p{IsHan}])(?:app|应用)$", RegexOption.IGNORE_CASE), "")
      .trim().trim('“', '”', '"', '\'', '「', '」')
    return name.takeIf { it.isNotBlank() && it.length <= 80 }
  }
}
