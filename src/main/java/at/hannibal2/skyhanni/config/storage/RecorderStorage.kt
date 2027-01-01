package at.hannibal2.skyhanni.config.storage

import at.hannibal2.skyhanni.test.recorder.RecordSubject
import at.hannibal2.skyhanni.test.recorder.RecorderSession
import com.google.gson.annotations.Expose

class RecorderStorage {
    @Expose
    val sessions: MutableList<RecorderSession> = mutableListOf()

    @Expose
    val subjects: MutableMap<String, RecordSubject> = mutableMapOf()
}
