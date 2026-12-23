package com.ninonime.desktop.ui.schedule

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.ninonime.app.data.wibNow
import com.ninonime.desktop.boot.Boot
import com.ninonime.desktop.nav.LocalNavigator
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ScheduleScreen() {
    val nav = LocalNavigator.current
    var day by rememberSaveable { mutableIntStateOf(wibNow().day) }
    var kind by rememberSaveable { mutableStateOf("all") }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { Boot.scope.launch { ScheduleModel.load() }; while (true) { delay(30_000); now = System.currentTimeMillis() } }
    ScheduleContent(
        ScheduleData(day, kind, WEEK.associateWith { ScheduleModel.day(it, kind) }, now, ScheduleModel.failed), { day = it }, { kind = it }, nav::open,
    ) { Boot.scope.launch { ScheduleModel.load(force = true) } }
}
