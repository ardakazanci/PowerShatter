package io.github.ardakazanci.powershatter.license

import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.ActionUiKind
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.DataContext
import com.intellij.openapi.actionSystem.Presentation
import com.intellij.openapi.actionSystem.ex.ActionUtil
import com.intellij.openapi.components.Service
import com.intellij.ui.LicensingFacade

/**
 * Whether the paid effects may run: cracks on lines with errors, and their gold. Everything else is free.
 * The IDE does the talking to JetBrains, so nothing here uses the network.
 */
@Service(Service.Level.APP)
class Subscription {
    private val check by lazy { LicenseCheck(resource("jetbrains-roots.pem")) }
    private var checked: String? = null
    private var checkedAt = 0L
    private var isValid = false

    /** Local builds have everything, so the paid effects can be worked on. Released versions don't end this way. */
    internal var isLocalBuild: Boolean =
        resource("version.txt").use { it.reader().readText() }.trim().endsWith("-SNAPSHOT")

    /** Cheap enough to ask on the EDT. The signature is checked again only for a new license, or after an hour. */
    val isActive: Boolean
        @Synchronized get() {
            if (isLocalBuild) return true
            // There's no facade until the IDE has loaded its licenses. LicenseStateListener reports when it has.
            val stamp = LicensingFacade.getInstance()?.getConfirmationStamp(PRODUCT_CODE) ?: return false
            val now = System.currentTimeMillis()
            if (stamp != checked || now - checkedAt !in 0..RECHECK_MILLIS) {
                isValid = check.isValid(stamp, now)
                checked = stamp
                checkedAt = now
            }
            return isValid
        }

    /** Opens the IDE's own dialog for subscribing or starting a trial. */
    fun request() {
        val actions = ActionManager.getInstance()
        // Which one there is depends on the IDE.
        val register = actions.getAction("RegisterPlugins") ?: actions.getAction("Register") ?: return
        val context = DataContext { if (it == "register.product-descriptor.code") PRODUCT_CODE else null }
        ActionUtil.performAction(register, AnActionEvent.createEvent(context, Presentation(), "", ActionUiKind.NONE, null))
    }

    private fun resource(name: String) = Subscription::class.java.getResourceAsStream("/license/$name")!!

    companion object {
        /** The same as in `product-descriptor` in plugin.xml. */
        const val PRODUCT_CODE = "PPOWERSHATTER"
        private const val RECHECK_MILLIS = 60 * 60 * 1000L
    }
}
