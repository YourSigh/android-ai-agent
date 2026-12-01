package dev.agent.runtime

import android.content.Context
import dev.agent.providers.ProviderConfig
import kotlinx.coroutines.flow.asStateFlow

/** Host facade. Core sessions and suggestion controllers remain usable without this Android host. */
class AgentRuntime(context: Context) {
  private val settings = RuntimeSettings(context.applicationContext)
  val snapshots = AgentAccessibilityService.snapshot.asStateFlow()
  val serviceConnected = AgentAccessibilityService.enabled.asStateFlow()
  fun start(): Boolean {
    val service = AgentAccessibilityService.connected ?: return false
    service.startObserver(); return true
  }
  fun stop() { settings.observerEnabled = false; AgentAccessibilityService.connected?.stopObserver() }
  fun configure(provider: ProviderConfig) { settings.saveProvider(provider); AgentAccessibilityService.connected?.reloadSettings() }
  fun configure(options: RuntimeOptions) { settings.saveOptions(options); AgentAccessibilityService.connected?.reloadSettings() }
}
