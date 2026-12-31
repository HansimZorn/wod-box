package com.hansimzorn.wodbox

import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.rules.ExternalResource

/** Beantwortet die Equipment-Frage, bevor die App startet. Ohne Angabe ist alles vorhanden. */
class MyEquipmentRule(vararg val ids: String) : ExternalResource() {
    override fun before() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<WodBoxApp>()
        app.userData.dao().saveMyEquipment(ids.toSet().ifEmpty { app.catalog.equipment.map { it.id }.toSet() })
    }
}
