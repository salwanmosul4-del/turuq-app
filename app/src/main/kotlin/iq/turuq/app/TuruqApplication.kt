package iq.turuq.app

import android.app.Application
import android.content.Intent
import iq.turuq.core.TuruqApp
import iq.turuq.core.TuruqAppProvider
import org.maplibre.android.MapLibre

class TuruqApplication : Application(), TuruqAppProvider {
    override lateinit var turuq: TuruqApp
        private set

    override fun onCreate() {
        super.onCreate()
        // عملية شاشة الخطأ لا تحمّل الخريطة ولا غيرها حتى لا تنهار هي أيضاً
        if (isCrashProcess()) return
        installCrashScreen()
        MapLibre.getInstance(this)
        turuq = TuruqApp(this)
        turuq.maps.schedule()
    }

    private fun isCrashProcess(): Boolean {
        val name = if (android.os.Build.VERSION.SDK_INT >= 28) getProcessName() else {
            val am = getSystemService(ACTIVITY_SERVICE) as android.app.ActivityManager
            am.runningAppProcesses?.firstOrNull { it.pid == android.os.Process.myPid() }?.processName
        }
        return name?.endsWith(":crash") == true
    }

    /** عند أي انهيار نعرض سبب الخطأ بدل أن يُغلق التطبيق دون أثر. */
    private fun installCrashScreen() {
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try {
                val sw = java.io.StringWriter()
                e.printStackTrace(java.io.PrintWriter(sw))
                val report = ("الإصدار: " + android.os.Build.VERSION.RELEASE + " / " + android.os.Build.MODEL +
                    "\nالخيط: " + t.name + "\n\n" + sw.toString()).take(20000)
                startActivity(
                    Intent(this, CrashActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                        .putExtra("trace", report)
                )
            } catch (_: Throwable) {
            }
            android.os.Process.killProcess(android.os.Process.myPid())
            System.exit(10)
        }
    }
}
