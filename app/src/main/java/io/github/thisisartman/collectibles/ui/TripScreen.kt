package io.github.thisisartman.collectibles.ui

import androidx.compose.material.icons.outlined.Route
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarDuration
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import io.github.thisisartman.collectibles.R
import io.github.thisisartman.collectibles.alerts.AlertSettings
import io.github.thisisartman.collectibles.alerts.TripModeService
import io.github.thisisartman.collectibles.data.ItemRow
import io.github.thisisartman.collectibles.data.Leg
import io.github.thisisartman.collectibles.data.RailGraph
import io.github.thisisartman.collectibles.data.RoadPoint
import io.github.thisisartman.collectibles.data.RoadRouter
import io.github.thisisartman.collectibles.data.SavedTrip
import io.github.thisisartman.collectibles.data.TripPart
import io.github.thisisartman.collectibles.data.TripParts
import io.github.thisisartman.collectibles.data.TripPlan
import io.github.thisisartman.collectibles.data.TripRules
import io.github.thisisartman.collectibles.data.TripStop
import io.github.thisisartman.collectibles.data.TripThing
import io.github.thisisartman.collectibles.data.legsFor
import io.github.thisisartman.collectibles.location.distanceM
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Route trips (#46, #60, #62): by train from one station to another on the bundled lines, by car through places in
 * order, or both in one trip (owner, 2026-12-09), with what is near each stop. Only what is near where you get on and
 * off counts. "Start trip" is Trip mode with this route; "Already went" ticks what you got along it; "Share" sends the
 * plan as text (#69).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TripScreen(vm: MainViewModel, nav: NavHostController, snackbar: SnackbarHostState, onBack: () -> Unit, onAlready: () -> Unit) {
    val ja = isJapanese()
    val context = LocalContext.current
    val alerts: AlertsViewModel = hiltViewModel()
    val rows by vm.rows.collectAsStateWithLifecycle()
    val graph by vm.railGraph.collectAsStateWithLifecycle()
    val lines by vm.lines.collectAsStateWithLifecycle()
    val here by vm.here.collectAsStateWithLifecycle()
    val saved = remember { vm.currentTrip() }
    // The trip in parts, by train and by car (owner, 2026-12-09), kept as text so it survives the page being rebuilt
    var partsText by rememberSaveable { mutableStateOf(TripParts.encode(saved?.allParts ?: listOf(TripPart.Rail(null, null)))) }
    val parts = remember(partsText) { TripParts.decode(partsText).ifEmpty { listOf(TripPart.Rail(null, null)) } }
    var getOff by rememberSaveable { mutableStateOf(saved?.getOff?.toList() ?: emptyList()) }
    // Set when the stops change: where you get off goes back to the last stop and each change of train and car
    var resetOff by rememberSaveable { mutableStateOf(false) }
    // How far from a stop counts as near (owner, 2026-12-09): one value for the whole trip, 2 km to start with
    var radiusM by rememberSaveable { mutableStateOf(saved?.radiusM ?: TripRules.RADIUS_M) }
    var picking by remember { mutableStateOf<Pair<Int, Boolean>?>(null) } // the part, and true: choosing From
    var editingRoad by remember { mutableStateOf<Int?>(null) }
    var linkOpen by remember { mutableStateOf(false) }
    var routing by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }
    val tripOn = remember(tick) { alerts.settings.tripOn }
    val until = remember(tick) { Dates.time(alerts.settings.tripUntilMs) }
    val scope = rememberCoroutineScope()
    val byId = remember(rows) { rows.associateBy { it.item.id } }
    val lineName = remember(lines, ja) { lines.associate { it.id to (if (ja) it.nameJa else it.nameRomaji ?: it.nameJa) } }
    val stations = remember(rows, graph) { rows.filter { graph.has(it.item.id) } }
    // Only once the database has answered, so the message doesn't flash while it loads (#275)
    val loaded by vm.rowsOrNull.collectAsStateWithLifecycle()
    val noLines = loaded != null && stations.isEmpty()
    val openRegions: () -> Unit = { MoreStart.regions(); nav.openMore() }

    fun setParts(p: List<TripPart>, defaults: Boolean = true) {
        partsText = TripParts.encode(p.ifEmpty { listOf(TripPart.Rail(null, null)) })
        if (defaults) resetOff = true
    }
    fun setPart(i: Int, p: TripPart, defaults: Boolean = true) = setParts(parts.toMutableList().also { it[i] = p }, defaults)

    val legsByPart = remember(graph, parts) { parts.map { p -> (p as? TripPart.Rail)?.let { graph.legsFor(it) } } }
    val plan: TripPlan? = remember(parts, legsByPart, rows, getOff, radiusM) {
        TripRules.planTrip(parts, { r -> legsByPart.getOrNull(parts.indexOf(r)) }, rows, getOff.toSet(), radiusM)?.takeIf { it.stops.isNotEmpty() }
    }
    val hasRoad = parts.any { it is TripPart.Road }
    fun stopName(s: TripStop) = s.label ?: byId[s.stationId]?.item?.displayName(ja) ?: s.stationId

    // New stops: get off at the last, and where train and car meet (owner, 2026-12-08); you get on at the first
    LaunchedEffect(plan, resetOff) {
        val p = plan ?: return@LaunchedEffect
        if (resetOff) { resetOff = false; getOff = p.defaultOff.toList() }
    }

    // The road between a car part's stops, fetched once when its stops change (owner, 2026-12-09: online when planning
    // is fine). Without it the stops are joined by straight lines, and what is near the road is only roughly right
    val tried = remember { mutableSetOf<String>() }
    val roadOffline = stringResource(R.string.trip_road_offline)
    val roadNone = stringResource(R.string.trip_road_none)
    LaunchedEffect(partsText) {
        var cur = parts
        for (i in cur.indices) {
            val road = cur[i] as? TripPart.Road ?: continue
            if (!road.complete || road.shape.isNotEmpty() || !tried.add(TripParts.encode(listOf(road)))) continue
            routing = true
            val r = RoadRouter.route(road.points)
            routing = false
            if (r is RoadRouter.Result.Route) cur = cur.toMutableList().also { it[i] = road.copy(shape = r.shape) }
            else scope.launch { snackbar.showSnackbar(if (r == RoadRouter.Result.Offline) roadOffline else roadNone, withDismissAction = true) }
        }
        if (cur != parts) setParts(cur, defaults = false)
    }

    // Today's plan is kept for Trip mode and "Already went", and forgets itself at midnight
    LaunchedEffect(partsText, getOff, plan, radiusM) {
        val p = plan ?: return@LaunchedEffect
        val points = p.stopPoints { id -> byId[id]?.item?.displayName(ja) }
        vm.saveTrip(
            SavedTrip(
                p.stops.first().stationId, p.stops.last().stationId, (parts.first() as? TripPart.Rail)?.localOnly == true, getOff.toSet(),
                p.stops.filterNot { it.road }.map { it.stationId }, AlertSettings.endOfDay(), radiusM, parts, points,
            ),
        )
        alerts.geofences.refreshInBackground()
    }

    // A Google Maps link shared to the app from Maps (owner, 2026-12-09: planning is mainly from Maps)
    val sharedLink by vm.tripLink.collectAsStateWithLifecycle()
    LaunchedEffect(sharedLink) { if (sharedLink != null) linkOpen = true }

    val tripPerms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        startTrip(context, alerts); tick++
    }

    val routePts = remember(plan) { plan?.path.orEmpty() }
    val routePins = remember(plan) { plan?.stops.orEmpty().flatMap { s -> (s.things + s.along).mapNotNull { it.row.toPin() } } }
    // The route on a map: on a phone above the stops, on a tablet behind the sheet (upright) or beside the plan
    @Composable
    fun RouteMap(modifier: Modifier, inCard: Boolean, bottomInset: androidx.compose.ui.unit.Dp) = MeguriMap(
        description = stringResource(R.string.trip_map_desc),
        pins = routePins,
        here = here.fix?.let { it.lat to it.lng },
        route = routePts,
        onPinTap = { nav.openItem(it) },
        modifier = modifier, inCard = inCard, bottomInset = bottomInset,
    )

    // Where the next part starts: the last stop of the trip so far
    fun continueBy(train: Boolean) {
        val last = plan?.stops?.lastOrNull() ?: return
        val la = last.lat; val ln = last.lng
        if (train) {
            // The station at the end of the drive, when there is one within 2 km
            val from = if (!last.road) last.stationId else if (la == null || ln == null) null else stations
                .mapNotNull { r -> r.item.lat?.let { a -> r.item.lng?.let { b -> r to distanceM(la, ln, a, b) } } }
                .filter { it.second <= TripRules.RADIUS_M }.minByOrNull { it.second }?.first?.item?.id
            setParts(parts + TripPart.Rail(from, null))
            picking = parts.size to (from == null)
        } else {
            if (la == null || ln == null) return
            setParts(parts + TripPart.Road(listOf(RoadPoint(stopName(last), la, ln))))
            editingRoad = parts.size
        }
    }

    // "Stop here" on something along the road: a new stop at it, where you get off, in the car part it is on
    fun stopHere(stop: TripStop, t: io.github.thisisartman.collectibles.data.TripThing) {
        val i = t.row.item
        val la = i.lat ?: return
        val ln = i.lng ?: return
        val pi = parts.indexOfFirst { it is TripPart.Road && it.points.any { p -> p.id == stop.stationId } }.takeIf { it >= 0 }
            ?: parts.indexOfFirst { p ->
                p is TripPart.Road && p.points.firstOrNull()?.let { f -> stop.lat != null && stop.lng != null && distanceM(f.lat, f.lng, stop.lat, stop.lng) <= TripRules.CHANGE_M } == true
            }
        if (pi < 0) return
        val road = parts[pi] as TripPart.Road
        val at = (road.points.indexOfFirst { it.id == stop.stationId } + 1).coerceIn(1, road.points.size - 1)
        val pt = RoadPoint(i.displayName(ja), la, ln)
        setPart(pi, road.copy(points = road.points.toMutableList().also { it.add(at, pt) }, shape = emptyList()), defaults = false)
        getOff = getOff + pt.id
    }

    // The plan: the parts, route choice, stops and Start trip. [showMap] puts the small map above the stops (phones);
    // [fillList] lets the stops take the rest of the height, else an upright tablet's sheet is only as tall as the plan
    @Composable
    fun androidx.compose.foundation.layout.ColumnScope.Plan(showMap: Boolean, fillList: Boolean) {
        TopAppBar(
            windowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
            // The first Trip (#224)
            title = { Text(stringResource(R.string.trip_screen)) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back)) } },
            actions = {
                // Clearing the plan can be undone (ergonomics review, finding 9)
                if (parts != listOf(TripPart.Rail(null, null))) IconButton(onClick = {
                    val was = TripUndo(partsText, getOff)
                    setParts(emptyList()); vm.clearTrip(); alerts.geofences.refreshInBackground()
                    scope.launch {
                        val r = snackbar.showSnackbar(context.getString(R.string.trip_cleared), context.getString(R.string.undo), duration = SnackbarDuration.Short)
                        if (r == SnackbarResult.ActionPerformed) { partsText = was.parts; resetOff = false; getOff = was.getOff }
                    }
                }) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.trip_clear_desc))
                }
                IconButton(onClick = { nav.navigate("trip-report") }) {
                    // Bars without the filled square, in the style of Clear and Share beside it (review T2, #324)
                    Icon(Icons.Filled.BarChart, contentDescription = stringResource(R.string.trip_report))
                }
                IconButton(enabled = plan != null, onClick = {
                    val p = plan ?: return@IconButton
                    shareTrip(context, p, legsByPart.filterNotNull().flatten(), ::stopName, byId, lineName, ja, hasRoad, radiusM)
                }) { Icon(Icons.Filled.Share, contentDescription = stringResource(R.string.trip_share)) }
            },
        )
        // Each part: From and To by train, with a swap; the places by car. The tour's Trip step points at the first
        // (#236), and the first Trip's tip (#315). It scrolls with the stops, so a trip in several parts leaves room
        @Composable
        fun Editor() = Column(Modifier.fillMaxWidth()) {
        parts.forEachIndexed { i, part ->
            val car = part is TripPart.Road
            // Each part on its own: a header line saying what it is, with its one action, and the fields at full width
            // below (owner, 2026-12-10: the parts were cramped between the icon column and the buttons)
            Column(
                Modifier.fillMaxWidth().then(if (i == 0) Modifier.tourTarget(TourStep.TRIP).tipAnchor(TipId.TRIP) else Modifier)
                    .padding(start = 16.dp, end = 4.dp, top = if (i == 0) 0.dp else 12.dp),
            ) {
                if (i == 0) TipHost(TipId.TRIP, lines = listOf(TipLine(androidx.compose.material.icons.Icons.Outlined.Route, null, stringResource(R.string.tip_trip))))
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painterResource(if (car) R.drawable.ic_car else if (parts.size > 1) R.drawable.ic_type_station else R.drawable.ic_route),
                        contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(if (car) R.string.trip_part_car else R.string.trip_part_train),
                        Modifier.weight(1f).semantics { heading() },
                        style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
                    )
                    when {
                        // A later part can be taken off again
                        i > 0 -> IconButton(onClick = { setParts(parts.filterIndexed { j, _ -> j != i }) }) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(if (car) R.string.trip_remove_car else R.string.trip_remove_train))
                        }
                        part is TripPart.Rail -> IconButton(enabled = part.from != null || part.to != null, onClick = { setPart(i, part.copy(from = part.to, to = part.from)) }) {
                            Icon(painterResource(R.drawable.ic_swap_vert), contentDescription = stringResource(R.string.trip_swap))
                        }
                    }
                }
                Column(Modifier.padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    when (part) {
                        is TripPart.Rail -> {
                            StationField(stringResource(R.string.trip_from), part.from?.let { byId[it] }, ja) { picking = i to true }
                            StationField(stringResource(R.string.trip_to), part.to?.let { byId[it] }, ja) { picking = i to false }
                        }
                        is TripPart.Road -> RoadField(part) { editingRoad = i }
                    }
                }
                // Fast or local lines, when they differ
                if (part is TripPart.Rail && part.from != null && part.to != null) {
                    val fast = remember(graph, part.from, part.to) { graph.route(part.from, part.to) }
                    val local = remember(graph, part.from, part.to) { graph.route(part.from, part.to, avoid = RailGraph.SHINKANSENS) }
                    if (fast != null && local != null && fast != local) {
                        val fastDesc = stringResource(R.string.trip_shinkansen_desc)
                        val localDesc = stringResource(R.string.trip_local_desc)
                        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = !part.localOnly, onClick = { setPart(i, part.copy(localOnly = false), defaults = false) },
                                label = { Text(stringResource(R.string.trip_shinkansen), Modifier.clearAndSetSemantics {}) },
                                leadingIcon = { Icon(painterResource(R.drawable.ic_type_station), contentDescription = null, modifier = Modifier.size(18.dp)) },
                                modifier = Modifier.semantics { contentDescription = fastDesc })
                            FilterChip(selected = part.localOnly, onClick = { setPart(i, part.copy(localOnly = true), defaults = false) },
                                label = { Text(stringResource(R.string.trip_local), Modifier.clearAndSetSemantics {}) },
                                leadingIcon = { Icon(painterResource(R.drawable.ic_type_station), contentDescription = null, modifier = Modifier.size(18.dp)) },
                                modifier = Modifier.semantics { contentDescription = localDesc })
                        }
                    }
                }
            }
        }
        // A Google Maps link fills the part being planned, so it sits with the parts (owner, T1 C, #324); once every
        // part is planned, the trip can go on by train or by car (owner, 2026-12-09), from where it ends
        val lastName = plan?.stops?.lastOrNull()?.let { stopName(it) }
        Row(Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()).padding(start = 4.dp, top = 8.dp)) {
            if (parts.any { !it.complete }) TextButton(onClick = { linkOpen = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(painterResource(R.drawable.ic_link), contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.trip_link_paste))
            }
            else if (plan != null) {
                val byTrain = if (lastName != null) stringResource(R.string.trip_continue_train_from, lastName) else stringResource(R.string.trip_continue_train)
                val byCar = if (lastName != null) stringResource(R.string.trip_continue_car_from, lastName) else stringResource(R.string.trip_continue_car)
                TextButton(onClick = { continueBy(train = true) }, modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = byTrain }) {
                    Icon(painterResource(R.drawable.ic_type_station), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.trip_continue_train), Modifier.clearAndSetSemantics {})
                }
                TextButton(onClick = { continueBy(train = false) }, modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = byCar }) {
                    Icon(painterResource(R.drawable.ic_car), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.trip_continue_car), Modifier.clearAndSetSemantics {})
                }
            }
        }
        // How far from a stop counts as near, for the list, the counts, the alerts and the map (owner, 2026-12-09)
        if (parts.all { it.complete }) RadiusRow(radiusM) { radiusM = it }
        if (routing) androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp))
        }
        val railMissing = parts.any { it is TripPart.Rail && !it.complete }
        when {
            // Lines come with a region download; with none on the phone the picker would be empty (#275)
            noLines && railMissing -> {
                Column(Modifier.weight(1f, fill = fillList).verticalScroll(androidx.compose.foundation.rememberScrollState())) { Editor(); NoLines(openRegions) }
                StopWhileOn(tripOn, until) { TripModeService.stop(context); tick++ }
            }
            parts.any { !it.complete } || plan == null -> {
                Column(Modifier.weight(1f, fill = fillList).verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                    Editor()
                    Hint(stringResource(if (plan == null && parts.all { it.complete }) R.string.trip_no_route else if (railMissing) R.string.trip_empty else R.string.trip_road_more))
                }
                StopWhileOn(tripOn, until) { TripModeService.stop(context); tick++ }
            }
            else -> {
                val p = plan
                // The map under the top bar on a phone; the parts and stops scroll below it
                if (showMap) RouteMap(Modifier.fillMaxWidth().height(180.dp), inCard = false, bottomInset = 0.dp)
                LazyColumn(Modifier.weight(1f, fill = fillList).fillMaxWidth()) {
                    item(key = "editor") { Editor() }
                    item(key = "summary") {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(if (hasRoad) R.string.trip_summary_stops else R.string.trip_summary, p.stops.size, p.toCollect), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                            val alreadyDesc = stringResource(R.string.trip_already_desc)
                            OutlinedButton(onClick = onAlready, contentPadding = PaddingValues(horizontal = 12.dp), modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = alreadyDesc }) {
                                Icon(painterResource(R.drawable.ic_history), contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.trip_already), Modifier.clearAndSetSemantics {})
                            }
                        }
                    }
                    // By place in the trip: a station can come twice (there by train, back by car)
                    itemsIndexed(p.stops, key = { n, s -> "$n:${s.stationId}" }) { n, s ->
                        StopRow(
                            stop = s, name = stopName(s), ja = ja,
                            first = n == 0, last = n == p.stops.lastIndex,
                            changeName = s.changeTo?.let { lineName[it] },
                            changeMode = if (s.change) p.stops.getOrNull(n + 1)?.road else null,
                            onToggle = { getOff = if (s.getOff) getOff - s.stationId else getOff + s.stationId },
                            onOpen = { nav.openItem(it) },
                            onStopHere = { t -> stopHere(s, t) },
                        )
                    }
                }
                HorizontalDivider()
                if (tripOn) Text(stringResource(R.string.trip_on_note, until), Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                val startDesc = stringResource(if (tripOn) R.string.trip_stop_trip_desc else R.string.trip_start_desc)
                Button(
                    onClick = {
                        if (tripOn) TripModeService.stop(context)
                        else if (!startTrip(context, alerts, askFirst = true)) tripPerms.launch(foregroundAlertPermissions())
                        tick++
                    },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).heightIn(min = 48.dp).semantics { contentDescription = startDesc },
                ) {
                    Icon(painterResource(if (tripOn) R.drawable.ic_stop else R.drawable.ic_type_station), contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(if (tripOn) R.string.trip_stop_trip else R.string.trip_start), Modifier.clearAndSetSemantics {})
                }
            }
        }
    }

    val wide = rememberWideLayout()
    if (wide == null) Column(Modifier.fillMaxSize()) { Plan(showMap = true, fillList = true) }
    else {
        // Tablets (#151): the route always goes on the app's one map (#309), never a second map in the sheet.
        // Upright the plan is in a sheet as tall as it needs, the route framed above it; one-handed sideways (#306)
        // the plan is a panel beside the island; sideways (owner, 2026-12-14) the plan is in Nearby's panel on the
        // hand's side, the route on the map beside it
        var sheetPx by remember { mutableIntStateOf(0) }
        val density = androidx.compose.ui.platform.LocalDensity.current
        if (!wide.singlePane) {
            val left = WideLayout.sheetOnLeft(Handedness.hand(LocalContext.current))
            if (onWideMap()) ShowOnWideMap(
                MapSpec(
                    "trip", routePins, here.fix?.let { it.lat to it.lng }, onPinTap = { nav.openItem(it) }, route = routePts,
                    sideInset = CORNER_W + PANEL_W, sideLeft = left,
                ),
            ) else RouteMap(Modifier.fillMaxSize(), inCard = false, bottomInset = 0.dp)
            WidePageSheet(wide, side = true) {
                Column(Modifier.padding(horizontal = 8.dp)) { Plan(showMap = false, fillList = true) }
            }
        } else {
            val inset = if (wide.portrait) with(density) { sheetPx.toDp() } else 0.dp
            val screenW = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
            val side = if (wide.portrait) 0.dp else CORNER_W + OneHanded.sheetWidthDp(screenW).dp
            if (onWideMap()) ShowOnWideMap(
                MapSpec(
                    "trip", routePins, here.fix?.let { it.lat to it.lng }, onPinTap = { nav.openItem(it) }, route = routePts,
                    bottomInset = inset, sideInset = side, sideLeft = wide.hand == Hand.LEFT,
                ),
            ) else RouteMap(Modifier.fillMaxSize(), inCard = false, bottomInset = inset)
            // One pane: only the list shows, so the page is empty
            WidePanes(
                wide, pageOpen = false,
                list = { Plan(showMap = false, fillList = !wide.portrait) },
                page = {},
                onSheetHeight = { sheetPx = it },
            )
        }
    }

    picking?.let { (pi, choosingFrom) ->
        val part = parts.getOrNull(pi) as? TripPart.Rail
        if (part == null) { picking = null; return@let }
        StationPicker(
            stations = stations,
            here = here.fix?.let { it.lat to it.lng }, ja = ja,
            onDismiss = { picking = null },
            onRegions = if (noLines) { { picking = null; openRegions() } } else null,
            // Picking the other end's station swaps the two, rather than a trip from a station to itself
            onPick = { id ->
                setPart(pi, when {
                    choosingFrom && id == part.to -> part.copy(from = id, to = part.from)
                    !choosingFrom && id == part.from -> part.copy(from = part.to, to = id)
                    choosingFrom -> part.copy(from = id)
                    else -> part.copy(to = id)
                })
                picking = null
            },
        )
    }
    editingRoad?.let { pi ->
        val road = parts.getOrNull(pi) as? TripPart.Road
        if (road == null) { editingRoad = null; return@let }
        RoadDialog(
            points = road.points, rows = rows, here = here.fix?.let { it.lat to it.lng }, ja = ja,
            search = { q -> vm.findPlace(q, ja) },
            onDismiss = { editingRoad = null },
            onDone = { pts ->
                editingRoad = null
                if (pts != road.points) setPart(pi, TripPart.Road(pts))
            },
        )
    }
    if (linkOpen) {
        val farText = stringResource(R.string.trip_link_far)
        val modeText = stringResource(R.string.trip_link_mode)
        val missedText = stringResource(R.string.trip_link_missed)
        // The link plans the part still open, or else replaces the trip
        val target = parts.indexOfLast { !it.complete }.takeIf { it >= 0 }
        val replacedText = stringResource(R.string.trip_link_replaced)
        // The part still open takes the link; a drive goes on after a planned trip (train, then the car); otherwise
        // the link is a new trip, and the old one comes back with Undo
        fun put(p: TripPart) {
            when {
                target != null -> setPart(target, p)
                // The same drive shared again (same start and end) replaces its part, with the link's stops, instead of
                // coming twice (owner, 2026-12-10)
                p is TripPart.Road && plan != null -> {
                    val same = parts.indexOfFirst { o ->
                        o is TripPart.Road && o.points.firstOrNull()?.id == p.points.firstOrNull()?.id && o.points.lastOrNull()?.id == p.points.lastOrNull()?.id
                    }
                    if (same >= 0) setPart(same, p) else setParts(parts + p)
                }
                else -> {
                    val was = TripUndo(partsText, getOff)
                    val had = plan != null
                    setParts(listOf(p))
                    if (had) scope.launch {
                        val r = snackbar.showSnackbar(replacedText, context.getString(R.string.undo), duration = SnackbarDuration.Short)
                        if (r == SnackbarResult.ActionPerformed) { partsText = was.parts; resetOff = false; getOff = was.getOff }
                    }
                }
            }
        }
        LinkDialog(
            initial = sharedLink,
            read = { vm.readLink(it, ja) },
            onDismiss = { linkOpen = false; vm.tripLink.value = null },
            onEnds = { ends ->
                linkOpen = false; vm.tripLink.value = null
                val was = target?.let { parts[it] as? TripPart.Rail }
                put(TripPart.Rail(ends.from?.first ?: was?.from, ends.to?.first ?: was?.to))
                // Say when an end of the link is off the bundled lines, rather than snapping it quietly
                val far = listOfNotNull(ends.from, ends.to).filter { it.second > FAR_M }
                val notes = far.map { (id, m) -> farText.format(byId[id]?.item?.displayName(ja) ?: id, distanceLabel(context, m)) } +
                    listOfNotNull(ends.mode?.takeIf { it != "transit" }?.let { modeText.format(it) })
                if (notes.isNotEmpty()) scope.launch { snackbar.showSnackbar(notes.joinToString("\n"), withDismissAction = true, duration = androidx.compose.material3.SnackbarDuration.Long) }
            },
            onRoad = { road ->
                linkOpen = false; vm.tripLink.value = null
                put(TripPart.Road(road.points))
                if (road.missed > 0) scope.launch { snackbar.showSnackbar(missedText.format(road.missed), withDismissAction = true, duration = androidx.compose.material3.SnackbarDuration.Long) }
            },
        )
    }
}

@Composable
private fun RadiusRow(radiusM: Double, onPick: (Double) -> Unit) {
    // Owner, 2026-12-10: "Within" alone said nothing; it is how far from each stop counts and gets alerts
    val about = stringResource(R.string.trip_radius_about)
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Text(
            stringResource(R.string.trip_radius),
            Modifier.padding(horizontal = 16.dp).clearAndSetSemantics { heading(); contentDescription = about },
            style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TripRules.RADII.forEach { m ->
                val d = stringResource(R.string.trip_radius_chip, radiusLabel(m))
                FilterChip(selected = m == radiusM, onClick = { onPick(m) }, label = { Text(radiusLabel(m), Modifier.clearAndSetSemantics {}) },
                    modifier = Modifier.semantics { contentDescription = d })
            }
        }
    }
}

/** "500 m", "2 km": whole numbers, as on the chips. */
@Composable
fun radiusLabel(m: Double): String =
    if (m < 1000) stringResource(R.string.m, m.toInt().toString()) else stringResource(R.string.km, (m / 1000).toInt().toString())

/** A link end further than this from its station is "off the bundled lines". */
private const val FAR_M = 3_000.0

@Composable
private fun Hint(text: String) {
    Text(text, Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** No railway lines on the phone yet: they come with a region, so offer Settings › Regions (#275). */
@Composable
private fun NoLines(onRegions: () -> Unit) {
    Column(Modifier.padding(16.dp)) {
        Text(stringResource(R.string.trip_no_lines), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedButton(onClick = onRegions, modifier = Modifier.padding(top = 8.dp).heightIn(min = 48.dp)) {
            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.book_get_region))
        }
    }
}

@Composable
private fun StationField(label: String, station: ItemRow?, ja: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .tapShape(RoundedCornerShape(12.dp), onClickLabel = stringResource(R.string.trip_pick_again), role = Role.Button, onClick = onClick),
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(56.dp))
            Text(
                station?.item?.displayName(ja) ?: stringResource(R.string.trip_pick_station),
                style = MaterialTheme.typography.bodyLarge,
                color = if (station == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun StopRow(
    stop: TripStop, name: String, ja: Boolean, first: Boolean, last: Boolean, changeName: String?,
    /** Where train and car meet: true when the car comes next, false the train. */
    changeMode: Boolean?,
    onToggle: () -> Unit, onOpen: (String) -> Unit, onStopHere: (TripThing) -> Unit,
) {
    val rail = MaterialTheme.colorScheme.primary
    val openLabel = stringResource(R.string.trip_open_item)
    // Intrinsic height, so the line between the dots fills the row (it was missing in the first review)
    Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min).heightIn(min = 56.dp).padding(start = 16.dp, end = 8.dp)) {
        // The line: a dot per station, larger where you get off
        Box(Modifier.width(20.dp).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
            Surface(Modifier.padding(top = 4.dp).width(3.dp).fillMaxHeight(), color = rail.copy(alpha = if (last) 0f else 0.5f)) {}
            Surface(
                Modifier.padding(top = 14.dp).size(if (stop.getOff) 14.dp else 10.dp),
                shape = CircleShape,
                color = if (stop.getOff) rail else MaterialTheme.colorScheme.surface,
                border = androidx.compose.foundation.BorderStroke(2.dp, rail),
            ) {}
        }
        Column(Modifier.weight(1f).padding(start = 8.dp, top = 8.dp, bottom = 8.dp)) {
            // The station's own stamp is part of its line, not a second row with the same name (review 2026-11-07)
            val own = stop.things.firstOrNull { it.row.item.id == stop.stationId }
            Row(verticalAlignment = Alignment.CenterVertically) {
                // At least 48 dp tall, so the name is as easy to tap as the chip beside it (#275)
                Column(
                    Modifier.weight(1f).heightIn(min = 48.dp).then(if (own != null) Modifier.tapShape(role = Role.Button, onClickLabel = openLabel) { onOpen(stop.stationId) } else Modifier),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (first || last || stop.getOff) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    if (own != null) Row(verticalAlignment = Alignment.CenterVertically) {
                        val sub = buildList {
                            add(kindName(own.row.item))
                            if (own.row.collected) add(stringResource(R.string.state_collected))
                            else if (!own.counts) add(stringResource(if (stop.road) R.string.trip_if_stop else R.string.trip_if_off))
                        }.joinToString(", ")
                        if (own.row.collected) Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp).padding(end = 2.dp))
                        Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    own?.takeIf { !it.row.collected }?.let { ClosedWarning(it.row.item) }
                }
                val desc = stringResource(if (stop.road) R.string.trip_stop_desc else R.string.trip_get_off_desc, name)
                FilterChip(
                    selected = stop.getOff,
                    onClick = onToggle,
                    label = { Text(stringResource(if (stop.road) R.string.trip_stop_chip else R.string.trip_get_off), Modifier.clearAndSetSemantics {}) },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_walk), contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = desc },
                )
            }
            if (changeName != null) Text(stringResource(R.string.trip_change_to, changeName), Modifier.semantics { heading() }, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            if (changeMode != null) Text(stringResource(if (changeMode) R.string.trip_change_car else R.string.trip_change_train), Modifier.semantics { heading() }, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            stop.things.filter { it !== own }.forEach { t ->
                val r = t.row
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 40.dp).tapShape(role = Role.Button, onClickLabel = openLabel) { onOpen(r.item.id) }.alpha(if (t.counts || r.collected) 1f else 0.6f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Mark(r, 24.dp)
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(r.item.displayName(ja), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val sub = buildList {
                            add(kindName(r.item))
                            if (t.meters >= 25) add(distanceLabel(LocalContext.current, t.meters))
                            if (!t.counts && !r.collected) add(stringResource(if (stop.road) R.string.trip_if_stop else R.string.trip_if_off))
                        }.joinToString(", ")
                        Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (!r.collected) ClosedWarning(r.item)
                    }
                    if (r.collected) Icon(Icons.Filled.Check, contentDescription = stringResource(R.string.state_collected), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                }
            }
            // By car, what is near the road on the way to the next stop: not counted, but one tap makes it a stop
            if (stop.along.isNotEmpty()) Text(stringResource(R.string.trip_along), Modifier.padding(top = 6.dp).semantics { heading() }, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            stop.along.forEach { t ->
                val r = t.row
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).heightIn(min = 48.dp).tapShape(role = Role.Button, onClickLabel = openLabel) { onOpen(r.item.id) }, verticalAlignment = Alignment.CenterVertically) {
                        Mark(r, 24.dp)
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(r.item.displayName(ja), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val sub = buildList {
                                add(kindName(r.item))
                                add(stringResource(R.string.trip_off_road, distanceLabel(LocalContext.current, t.meters)))
                                if (r.collected) add(stringResource(R.string.state_collected))
                            }.joinToString(", ")
                            Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (!r.collected) ClosedWarning(r.item)
                        }
                    }
                    if (!r.collected) {
                        val stopDesc = stringResource(R.string.trip_stop_here_desc, r.item.displayName(ja))
                        TextButton(onClick = { onStopHere(t) }, modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = stopDesc }) {
                            Text(stringResource(R.string.trip_stop_here), Modifier.clearAndSetSemantics {})
                        }
                    }
                }
            }
        }
    }
}

/** A trip is today: say so when a stop's item is closed today or has closed already (0.5, opening hours). */
@Composable
private fun ClosedWarning(item: io.github.thisisartman.collectibles.data.Item) {
    val line = openLine(item)?.takeIf { it.closed } ?: return
    Text(line.text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun StationPicker(stations: List<ItemRow>, here: Pair<Double, Double>?, ja: Boolean, onDismiss: () -> Unit, onRegions: (() -> Unit)?, onPick: (String) -> Unit) {
    var q by remember { mutableStateOf("") }
    // Off the main thread (round 6 on the phone: one letter froze the app): each station's keys once per list, then
    // each search a moment after the last letter, the list before it staying on screen meanwhile
    val search = io.github.thisisartman.collectibles.data.StationSearch
    val entries by androidx.compose.runtime.produceState<List<io.github.thisisartman.collectibles.data.StationSearch.Entry<ItemRow>>?>(null, stations, ja) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            search.entries(stations, { r -> listOfNotNull(r.item.nameJa, r.item.nameRomaji) }, { it.item.displayName(ja) }) { r ->
                r.item.lat?.let { la -> r.item.lng?.let { la to it } }
            }
        }
    }
    val shown by androidx.compose.runtime.produceState(emptyList<ItemRow>(), entries, q, here) {
        val e = entries ?: return@produceState
        if (q.isNotBlank()) kotlinx.coroutines.delay(120)
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { search.rank(e, q, here, ::distanceM) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.trip_pick_station)) },
        text = {
            // No lines at all: say where they come from, rather than a search that finds nothing (#275)
            if (onRegions != null) NoLines(onRegions)
            else Column {
                OutlinedTextField(
                    value = q, onValueChange = { q = it }, singleLine = true,
                    label = { Text(stringResource(R.string.trip_station_search)) },
                    trailingIcon = { if (q.isNotEmpty()) IconButton(onClick = { q = "" }) { Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.nearby_search_clear)) } },
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(shown, key = { it.item.id }) { r ->
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp).tapShape { onPick(r.item.id) }.padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(r.item.displayName(ja), style = MaterialTheme.typography.bodyLarge)
                                val other = if (ja) r.item.nameRomaji else r.item.nameJa
                                if (other != null && other != r.item.displayName(ja)) Text(other, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (here != null && r.item.lat != null && r.item.lng != null) {
                                Text(distanceLabel(LocalContext.current, distanceM(here.first, here.second, r.item.lat, r.item.lng)),
                                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
    )
}

@Composable
private fun LinkDialog(initial: String?, read: suspend (String) -> LinkRead, onDismiss: () -> Unit, onEnds: (LinkRead.Ends) -> Unit, onRoad: (LinkRead.Road) -> Unit) {
    val context = LocalContext.current
    // Start with what is on the clipboard when it holds a web address (Share copies the link)
    var text by remember {
        mutableStateOf(
            initial ?: runCatching {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.takeIf { it.contains("http") }.orEmpty()
            }.getOrDefault(""),
        )
    }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()
    fun go() {
        busy = true; error = null
        scope.launch {
            when (val r = read(text)) {
                is LinkRead.Ends -> if (r.from == null && r.to == null) error = R.string.trip_link_missing else onEnds(r)
                is LinkRead.Road -> if (r.points.size < 2) error = R.string.trip_link_missing_road else onRoad(r)
                LinkRead.NotALink -> error = R.string.trip_link_not
                LinkRead.Offline -> error = R.string.trip_link_offline
            }
            busy = false
        }
    }
    LaunchedEffect(Unit) { if (initial != null) go() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.trip_link)) },
        text = {
            Column {
                OutlinedTextField(
                    value = text, onValueChange = { text = it; error = null },
                    label = { Text(stringResource(R.string.trip_link_hint)) },
                    maxLines = 4, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { if (text.isNotBlank() && !busy) go() }),
                )
                error?.let { Text(stringResource(it), Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(enabled = text.isNotBlank() && !busy, onClick = { go() }) {
                if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text(stringResource(R.string.trip_link_read))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
    )
}

fun distanceLabel(context: Context, m: Double): String = formatDistance(m).let { (res, v) -> context.getString(res, v) }

/** The plan as text for a message (#69): the ends, the lines, where to get off, what to collect, and a Directions link. */
private fun shareTrip(
    context: Context, p: TripPlan, legs: List<Leg>, name: (TripStop) -> String, byId: Map<String, ItemRow>,
    lineName: Map<String, String>, ja: Boolean, byCar: Boolean, radiusM: Double,
) {
    val first = p.stops.first()
    val last = p.stops.last()
    val text = buildString {
        appendLine(context.getString(R.string.trip_share_head, name(first), name(last)))
        if (legs.isNotEmpty()) appendLine(context.getString(R.string.trip_share_lines, legs.joinToString(" → ") { lineName[it.lineId] ?: it.lineId }))
        val off = p.stops.filter { it.getOff }.map(name)
        if (off.isNotEmpty()) appendLine(context.getString(R.string.trip_share_off, off.joinToString(", ")))
        val todo = p.stops.filter { s -> s.things.any { it.counts } }
        appendLine()
        if (todo.isEmpty()) appendLine(context.getString(R.string.trip_share_none)) else {
            appendLine(context.getString(R.string.trip_share_collect, distanceLabel(context, radiusM)))
            todo.forEach { s ->
                val things = s.things.filter { it.counts }.joinToString(", ") { t ->
                    t.row.item.displayName(ja) + if (t.meters >= 25) " (" + distanceLabel(context, t.meters) + ")" else ""
                }
                appendLine("· " + name(s) + ": " + things)
            }
        }
        fun at(s: TripStop) = (s.lat ?: byId[s.stationId]?.item?.lat)?.let { la -> (s.lng ?: byId[s.stationId]?.item?.lng)?.let { ln -> "$la,$ln" } }
        val a = at(first)
        val b = at(last)
        if (a != null && b != null) {
            appendLine()
            // By car: through the stops between, as Google Maps takes them (up to 9)
            val via = if (byCar) p.stops.drop(1).dropLast(1).filter { it.road || it.change }.mapNotNull { at(it) }.take(9) else emptyList()
            val url = "https://www.google.com/maps/dir/?api=1&origin=$a&destination=$b&travelmode=" + (if (byCar) "driving" else "transit") +
                (if (via.isNotEmpty()) "&waypoints=" + android.net.Uri.encode(via.joinToString("|")) else "")
            append(context.getString(R.string.trip_share_directions, url))
        }
    }.trim()
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, context.getString(R.string.trip_share)))
}

/** The plan as it was before its clear (X), for Undo. */
private data class TripUndo(val parts: String, val getOff: List<String>)

/** "Stop trip" stays on the page while a trip runs, with or without a plan (ergonomics review, finding 9). */
@Composable
private fun StopWhileOn(tripOn: Boolean, until: String, onStop: () -> Unit) {
    if (!tripOn) return
    Column(Modifier.fillMaxWidth()) {
        HorizontalDivider()
        Text(stringResource(R.string.trip_on_note, until), Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(onClick = onStop, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).heightIn(min = 48.dp)) {
            Icon(painterResource(R.drawable.ic_stop), contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.trip_stop_trip))
        }
    }
}

/** A car part on the Trip page: its places in order, tapped to change them. */
@Composable
private fun RoadField(part: TripPart.Road, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .tapShape(RoundedCornerShape(12.dp), onClickLabel = stringResource(R.string.trip_road_change), role = Role.Button, onClick = onClick),
    ) {
        val car = stringResource(R.string.trip_by_car)
        val desc = if (part.points.isEmpty()) "$car, " + stringResource(R.string.trip_road_add)
            else "$car, " + pluralStringResource(R.plurals.trip_road_desc, part.points.size, part.points.size, part.points.joinToString(", ") { it.name })
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp).clearAndSetSemantics { contentDescription = desc }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (part.points.isEmpty()) Text(stringResource(R.string.trip_road_add), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            part.points.forEachIndexed { n, p ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${n + 1}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.width(24.dp))
                    Text(p.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (part.points.size == 1) Text(stringResource(R.string.trip_road_add), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * A car part's places (owner, 2026-12-09: plan in the app too, not only from a Google Maps link): the stops in order,
 * each removable, and a search for more: collectibles and stations by name, places online, or where you are.
 */
@Composable
private fun RoadDialog(
    points: List<RoadPoint>, rows: List<ItemRow>, here: Pair<Double, Double>?, ja: Boolean,
    search: suspend (String) -> io.github.thisisartman.collectibles.data.PlaceLookup.Result,
    onDismiss: () -> Unit, onDone: (List<RoadPoint>) -> Unit,
) {
    var pts by remember { mutableStateOf(points) }
    var q by remember { mutableStateOf("") }
    var online by remember { mutableStateOf<List<RoadPoint>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()
    val hereName = stringResource(R.string.trip_road_here)
    val local = remember(rows, q) {
        if (q.isBlank()) emptyList() else {
            val k = io.github.thisisartman.collectibles.data.MapsLink.stationKey(q)
            rows.filter { r ->
                r.item.lat != null && r.item.lng != null && listOfNotNull(r.item.nameJa, r.item.nameRomaji).any { n ->
                    n.contains(q.trim(), ignoreCase = true) || (k.isNotEmpty() && io.github.thisisartman.collectibles.data.MapsLink.stationKey(n).contains(k))
                }
            // A station's stamp and its Ekitag are one place: listed once (Poco, 2026-12-09: the same name twice crashed)
            }.map { RoadPoint(it.item.displayName(ja), it.item.lat!!, it.item.lng!!) }.distinctBy { it.id + it.name }.take(8)
        }
    }
    fun look() {
        if (q.isBlank() || busy) return
        busy = true; note = null
        scope.launch {
            val r = search(q.trim())
            online = r.hits.take(8).map { RoadPoint(it.name, it.lat, it.lng) }
            note = when { r.offline -> R.string.trip_link_offline; r.hits.isEmpty() -> R.string.trip_road_nothing; else -> null }
            busy = false
        }
    }
    fun add(p: RoadPoint) { pts = pts + p; q = ""; online = emptyList(); note = null }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.trip_road_title)) },
        text = {
            LazyColumn(Modifier.heightIn(max = 480.dp)) {
                itemsIndexed(pts, key = { n, p -> "$n:${p.id}" }) { n, p ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.weight(1f).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
                            Text("${n + 1}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.width(24.dp))
                            Text(p.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(onClick = { pts = pts.filterIndexed { j, _ -> j != n } }) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.trip_road_remove, p.name))
                        }
                    }
                }
                item {
                    OutlinedTextField(
                        value = q, onValueChange = { q = it; note = null }, singleLine = true,
                        label = { Text(stringResource(R.string.trip_road_add)) },
                        trailingIcon = {
                            if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            else if (q.isNotBlank()) IconButton(onClick = { look() }) { Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.trip_road_search)) }
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { look() }),
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                    note?.let { Text(stringResource(it), Modifier.padding(top = 4.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
                    if (q.isBlank() && here != null) Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).tapShape { add(RoadPoint(hereName, here.first, here.second)) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(painterResource(R.drawable.ic_my_location), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(hereName, style = MaterialTheme.typography.bodyLarge)
                    }
                }
                itemsIndexed(local + online, key = { n, p -> "r:$n:${p.id}" }) { _, p ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).tapShape { add(p) }.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(painterResource(R.drawable.ic_type_place), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(p.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (here != null) Text(distanceLabel(LocalContext.current, distanceM(here.first, here.second, p.lat, p.lng)),
                            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onDone(pts) }) { Text(stringResource(R.string.trip_road_done)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
    )
}
