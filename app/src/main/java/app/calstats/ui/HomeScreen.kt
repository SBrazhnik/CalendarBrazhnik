package app.calstats.ui

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.draw.scale

import androidx.compose.material.icons.filled.KeyboardArrowDown

import androidx.compose.material.icons.filled.KeyboardArrowUp

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.DrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.SnackbarHostState
import app.calstats.ui.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.calstats.DrinkReminder
import app.calstats.MainViewModel
import app.calstats.RemoteConfig
import app.calstats.applyRemoteCategoryStyles
import app.calstats.R
import app.calstats.Screen
import app.calstats.Tab
import app.calstats.Updater
import kotlinx.coroutines.launch

/** Открыть боковое меню из любого модуля (кнопка ☰ в шапке). */
val LocalOpenDrawer = compositionLocalOf<(() -> Unit)?> { null }

@Composable
fun MenuButton() {
    val open = LocalOpenDrawer.current ?: return
    IconButton(onClick = open) { Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_menu), "Меню") }
}

/** Оболочка приложения: боковое меню со всеми модулями (как в corpdance.ru) и текущий модуль. */
@Composable
fun HomeScreen(vm: MainViewModel, snackbar: SnackbarHostState) {
    // Позиция прокрутки каждого модуля запоминается между переходами
    val tabSaver = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    // Android 13+: один раз просим разрешение на уведомления.
    val ctx = LocalContext.current
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 && vm.reminderEnabled && !DrinkReminder.canNotify(ctx) && !vm.notificationAsked) {
            vm.notificationAsked = true
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    LaunchedEffect(Unit) {
        RemoteConfig.refresh(ctx)
        applyRemoteCategoryStyles(vm, ctx)
    }
    // Выключенный модуль открыт — уходим на главную.
    LaunchedEffect(vm.disabledModules) { if (!vm.isEnabled(vm.tab)) vm.tab = Tab.HOME }
    LaunchedEffect(vm.tab) {
        app.calstats.Usage.module(ctx, vm.tab)
        app.calstats.CrashLog.note(ctx, vm.tab.title)
        ModuleGroups.remember(vm.tab)
        // «Тренировки» теперь раздел «Здоровья»
        // Тренировки, привычки и меню — разделы «Здоровья»
        ModuleGroups.IN_HEALTH[vm.tab]?.let { v -> vm.subViews["health"] = v; if (!vm.isEnabled(Tab.HEALTH)) vm.setModuleEnabled(Tab.HEALTH, true); vm.tab = Tab.HEALTH }
    }

    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    BackHandler(enabled = drawer.isOpen) { scope.launch { drawer.close() } }

    ModalNavigationDrawer(
        drawerState = drawer,
        // Открывается кнопкой ☰: свайп от края оставляем системному жесту «назад».
        gesturesEnabled = drawer.isOpen,
        drawerContent = { AppDrawer(vm, drawer) },
    ) {
        CompositionLocalProvider(LocalOpenDrawer provides { scope.launch { drawer.open() } }) {
            Box(Modifier.fillMaxSize()) {
                val lockMod = when (vm.tab) {
                    Tab.DOCS, Tab.CARDS -> app.calstats.ModuleLock.Mod.DOCS
                    Tab.NOTES, Tab.JOURNAL -> app.calstats.ModuleLock.Mod.NOTES
                    else -> null
                }
                val showTabs: @Composable () -> Unit = {
                Crossfade(
                    targetState = vm.tab,
                    label = "tab",
                    animationSpec = androidx.compose.animation.core.tween(durationMillis = if (vm.reduceMotion) 0 else 300),
                ) { t ->
                    val group = ModuleGroups.of(t)
                    CompositionLocalProvider(
                        LocalGroupTitle provides group?.title?.takeIf { t != Tab.FINANCE },
                        LocalModuleHeader provides (if (group != null && t != Tab.FINANCE) ({ GroupChips(vm, t) }) else null),
                    ) {
                    tabSaver.SaveableStateProvider(t.name) {
                    when (t) {
                        Tab.HOME -> DashboardTab(vm, snackbar)
                        Tab.CALENDAR -> CalendarTab(vm, snackbar)
                        Tab.TASKS -> TasksTab(vm, snackbar)
                        Tab.FINANCE -> FinanceTab(vm, snackbar)
                        Tab.HABITS -> HabitsTab(vm, snackbar)
                        Tab.HEALTH -> HealthTab(vm, snackbar)
                        Tab.DOCS -> DocsTab(vm, snackbar)
                        Tab.ACCOUNTS -> AccountsTab(vm, snackbar)
                        Tab.GUIDE -> GuideTab(vm, snackbar)
                        Tab.SHOPPING -> ShoppingTab(vm, snackbar)
                        Tab.CARDS -> CardsTab(vm, snackbar)
                        Tab.GOALS -> GoalsTab(vm, snackbar)
                        Tab.JOURNAL -> JournalTab(vm, snackbar)
                        Tab.CAR -> CarTab(vm, snackbar)
                        Tab.HOME_UTIL -> HomeUtilTab(vm, snackbar)
                        Tab.PETS -> PetsTab(vm, snackbar)
                        Tab.PROPERTY -> PropertyTab(vm, snackbar)
                        Tab.PANTRY -> PantryTab(vm, snackbar)
                        Tab.FAMILY -> FamilyTab(vm, snackbar)
                        Tab.AI -> AiTab(vm, snackbar)
                        Tab.WARDROBE -> WardrobeTab(vm, snackbar)
                        Tab.MONEY -> MoneyTab(vm, snackbar)
                        Tab.ANALYSIS -> AnalysisTab(vm, snackbar)
                        Tab.WISHES -> WishesTab(vm, snackbar)
                        Tab.NOTES -> NotesTab(vm, snackbar)
                        Tab.MEALS -> MealsTab(vm, snackbar)
                        Tab.WORKOUTS -> WorkoutsTab(vm, snackbar)
                        Tab.TRIPS -> TripsTab(vm, snackbar)
                        Tab.READING -> ReadingTab(vm, snackbar)
                        Tab.CHORES -> ChoresTab(vm, snackbar)
                        Tab.PLANTS -> PlantsTab(vm, snackbar)
                        Tab.PEOPLE -> FriendsTab(vm, snackbar)
                        Tab.PARCELS -> ParcelsTab(vm, snackbar)
                        Tab.DEV -> DevTab(vm, snackbar)
                        Tab.MOVIES -> MoviesTab(vm, snackbar)
                        Tab.CHILDREN -> ChildrenTab(vm, snackbar)
                        Tab.MESSAGES -> ChatTab(vm, snackbar)
                    }
                    }
                    }
                }
                }
                if (lockMod != null) ModuleLockGate(lockMod) { showTabs() } else showTabs()
                vm.update?.let { UpdateBar(vm, it, Modifier.align(Alignment.BottomCenter)) }
            }
        }
    }
}

@Composable
private fun AppDrawer(vm: MainViewModel, drawer: DrawerState) {
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    fun go(action: () -> Unit) {
        action()
        scope.launch { drawer.close() }
    }
    ModalDrawerSheet(
        drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        drawerShape = RoundedCornerShape(topEnd = 20.dp, bottomEnd = 20.dp),
        modifier = Modifier.width(292.dp),
        windowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
    ) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().navigationBarsPadding().padding(horizontal = 10.dp)) {
            // Шапка: аватар и имя — открывают профиль
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { go { vm.push(Screen.Profile) } }.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Avatar(vm, 44.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Зелёный ритм", style = MaterialTheme.typography.headlineSmall.copy(fontSize = 22.sp), maxLines = 1)
                    Text(
                        vm.work.meName.takeIf { it.isNotBlank() && it != "Я" } ?: "Профиль",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            DrawerItem({ ModuleIcon(Tab.HOME, vm.tab == Tab.HOME, 22.dp) }, "Главная", vm.tab == Tab.HOME) { go { vm.tab = Tab.HOME } }
            var editMenu by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("МОДУЛИ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                androidx.compose.material3.TextButton(onClick = { editMenu = !editMenu }) {
                    Text(if (editMenu) "Готово" else "Порядок", style = MaterialTheme.typography.labelMedium)
                }
            }
            if (editMenu) {
                val all = vm.moduleOrder.filter { it != Tab.HOME && it != Tab.ACCOUNTS && it != Tab.GUIDE && it !in ModuleGroups.CHILDREN }
                val shown = all.filter { vm.isEnabled(it) }
                Text(
                    "Стрелками меняйте порядок, переключателем — показывать ли модуль.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                )
                (shown + all.filter { !vm.isEnabled(it) }).forEach { t ->
                    val on = vm.isEnabled(t)
                    val i = shown.indexOf(t)
                    Row(Modifier.fillMaxWidth().height(48.dp).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.alpha(if (on) 1f else 0.4f)) { ModuleIcon(t, false, 20.dp) }
                        Spacer(Modifier.width(10.dp))
                        Text(t.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                        androidx.compose.material3.IconButton(onClick = { vm.moveInMenu(t, -1, shown) }, enabled = on && i > 0, modifier = Modifier.size(36.dp)) {
                            Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_chev_u), "Выше")
                        }
                        androidx.compose.material3.IconButton(onClick = { vm.moveInMenu(t, 1, shown) }, enabled = on && i in 0 until shown.lastIndex, modifier = Modifier.size(36.dp)) {
                            Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_chev_d), "Ниже")
                        }
                        androidx.compose.material3.Switch(checked = on, onCheckedChange = { vm.setModuleEnabled(t, it) }, modifier = Modifier.scale(0.75f))
                    }
                }
            } else {
                // Объединённые модули — одним пунктом: «Дом» (коммуналка, покупки, дела, растения, питомцы), «Финансы» (+ общие расходы)
                vm.moduleOrder.filter { it != Tab.ACCOUNTS && it != Tab.GUIDE && it != Tab.HOME && it !in ModuleGroups.CHILDREN && ModuleGroups.visibleInMenu(vm, it) }.forEach { t ->
                    val g = ModuleGroups.of(t)
                    val sel = vm.tab == t || (g != null && g.members.any { it.first == vm.tab })
                    DrawerItem({ ModuleIcon(t, false, 22.dp) }, g?.title ?: t.title, sel) { go { ModuleGroups.open(vm, ModuleGroups.entry(vm, t)) } }
                }
            }
            DrawerDivider()
            // «Подключения» — в «Профиль и настройки» → «Профиль»
            DrawerItem({ Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_user), null, Modifier.size(22.dp)) }, "Профиль и настройки", false) { go { vm.push(Screen.Profile) } }
            if (vm.isEnabled(Tab.GUIDE)) {
                DrawerItem({ ModuleIcon(Tab.GUIDE, false, 22.dp) }, Tab.GUIDE.title, vm.tab == Tab.GUIDE) { go { vm.tab = Tab.GUIDE } }
            }
            DrawerItem({ Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_info), null, Modifier.size(22.dp)) }, "О приложении", false) { go { vm.push(Screen.About) } }
            DrawerDivider()
            DrawerItem(
                { Icon(painterResource(R.drawable.ic_download), null, Modifier.size(22.dp)) },
                if (vm.update != null) "Обновить приложение" else "Обновления",
                false,
                badge = vm.update != null,
            ) { go { vm.push(Screen.Profile) } }
            DrawerItem({ Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_share), null, Modifier.size(22.dp)) }, "Скачать приложение", false) { go { Updater.shareDownloadLink(ctx) } }
            Spacer(Modifier.height(18.dp))
            // Декоративный знак внизу, как танцоры в меню corpdance
            Image(
                painterResource(R.drawable.ic_logo_mark),
                null,
                Modifier.align(Alignment.CenterHorizontally).size(120.dp).alpha(0.18f),
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun DrawerDivider() = HorizontalDivider(Modifier.padding(horizontal = 8.dp, vertical = 6.dp), color = MaterialTheme.colorScheme.outlineVariant)

/** Пункт меню: выбранный — контрастная «пилюля». */
@Composable
private fun DrawerItem(icon: @Composable () -> Unit, label: String, selected: Boolean, badge: Boolean = false, onClick: () -> Unit) {
    val bg = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent
    val fg = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface
    Row(
        Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(12.dp)).background(bg).clickable(onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides fg) {
            icon()
            Spacer(Modifier.width(14.dp))
            Text(label, style = MaterialTheme.typography.bodyLarge, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, color = fg, modifier = Modifier.weight(1f))
            if (badge) Box(Modifier.size(9.dp).clip(CircleShape).background(MaterialTheme.colorScheme.error))
        }
    }
}

/** Плашка «Новая версия» внизу экрана — как в corpdance. */
@Composable
private fun UpdateBar(vm: MainViewModel, r: Updater.Release, modifier: Modifier) {
    if (vm.updateDismissed) return
    val ctx = LocalContext.current
    Row(
        modifier.navigationBarsPadding().padding(12.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.inverseSurface).padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            when {
                vm.updateProgress != null -> "Загрузка ${vm.updateProgress}%"
                else -> "📲 Новая версия ${r.version}"
            },
            color = MaterialTheme.colorScheme.inverseOnSurface,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        if (vm.updateProgress == null) {
            TextButton(onClick = { vm.updateDismissed = true }) { Text("Позже", color = MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.7f)) }
            TextButton(onClick = { vm.installUpdate(ctx) }) { Text("Установить", color = MaterialTheme.colorScheme.inverseOnSurface, fontWeight = FontWeight.Bold) }
        }
    }
}
