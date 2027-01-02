package io.github.thisisartman.collectibles.ui

import androidx.compose.material.icons.outlined.Info
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import android.graphics.Color as AColor
import android.os.Bundle
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import io.github.thisisartman.collectibles.data.ItemType
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point
import kotlinx.coroutines.ensureActive

/** One item on a map. */
data class MapPin(
    val id: String, val lat: Double, val lng: Double, val type: ItemType, val collected: Boolean,
    val picture: String? = null, val cardCode: String? = null, val customTypeId: String? = null,
    // A Spot's own place kind (schema v10): drawn with that kind's icon
    val spotKind: PlaceKind? = null,
)

/**
 * The map (#47). The offline Niigata pack inside the trip area (#9, [OfflineMap]), online OpenFreeMap tiles elsewhere.
 * Pins are rounded tiles ([MapMarkers], look C): filled in the kind's colour when collected, a dashed edge when still
 * to get. [onPinTap] gets the item id.
 */
@Composable
fun MeguriMap(
    pins: List<MapPin>,
    here: Pair<Double, Double>?,
    modifier: Modifier = Modifier,
    interactive: Boolean = true,
    onPinTap: (String) -> Unit = {},
    onMapTap: () -> Unit = {},
    // Each increase moves the camera back to you (the recentre button, owner 2026-11-06)
    recenter: Int = 0,
    // Each increase fits the camera to the pins shown (search "Show on map", #67)
    fitTick: Int = 0,
    // When set, the camera is remembered under this name: coming back to the page puts the map where it was
    // instead of re-framing it (owner, 2026-11-07: the transition back to Nearby)
    memoryKey: String? = null,
    // Frame every pin and leave your position out of it: "Where you collected" shows your finds (#136)
    fitAllPins: Boolean = false,
    // A planned trip's line, station to station (#46); the camera fits it when the map first opens
    route: List<Pair<Double, Double>> = emptyList(),
    // A place whose screen position is reported as the camera moves, so a pin card can stay on its pin (#76)
    anchor: Pair<Double, Double>? = null,
    onAnchorScreen: (androidx.compose.ui.geometry.Offset?) -> Unit = {},
    // A map inside a card on a solid page: drawn as an ordinary view, since the default surface sits behind the
    // window and the page's background hid it completely (the profile page's map, 2026-11-07)
    inCard: Boolean = false,
    // Map-first start (#81, owner 2026-11-07): open on all of Japan, then fly in to you a moment after your
    // position arrives; without a position it stays on Japan. Pins alone never place the camera.
    startOnJapan: Boolean = false,
    // While true (the onboarding), stay on Japan and the chosen prefectures; fly in to you once it turns false
    holdOnJapan: Boolean = false,
    // Prefectures shaded on the map (the onboarding's region step, #81); the camera fits them above [bottomInset]
    highlight: List<io.github.thisisartman.collectibles.data.Prefecture> = emptyList(),
    // How strongly each shaded prefecture is filled, by its code, 0 to 1 (#300: a region downloading fills in as it
    // goes); a prefecture not named here gets the usual shade
    highlightLevel: Map<String, Float> = emptyMap(),
    // False keeps the camera on all of Japan instead of fitting the shaded prefectures (#300, Catalogue's map)
    frameHighlight: Boolean = true,
    bottomInset: androidx.compose.ui.unit.Dp = 0.dp,
    // A tablet's side sheet in landscape (#151): how much of the map's left ([sideLeft]) or right side it covers, so
    // fits and centring keep to the rest. None on phones
    sideInset: androidx.compose.ui.unit.Dp = 0.dp,
    sideLeft: Boolean = false,
    // A place opened in the tablet's sheet (#151): the camera moves to it, in the middle of the map left uncovered
    focusOn: Pair<Double, Double>? = null,
    // A place picked in Nearby's search (2026-12-22): each new [MapGoTo.tick] moves the camera there once, above the sheet
    goTo: MapGoTo? = null,
    // A tablet's one map for every page (#309): the page it shows now. A change keeps the last page's camera and puts
    // back this one's, or frames its pins the first time. Null on phones, where each page has a map of its own
    viewKey: String? = null,
    // One-handed mode (#306): My location and a lone pin also centre above [bottomInset], not only beside the sheet
    padMoves: Boolean = false,
    // What a screen reader says for the map, in place of MapLibre's "Showing a Map created with MapLibre" (TalkBack, 2026-12-10)
    description: String? = null,
    // A line for the app's log, for moves that did not happen (round 5: a place picked in search "did nothing")
    onLog: ((String) -> Unit)? = null,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    // The app's theme, not only the phone's: Light or Dark can be chosen in Appearance
    val dark = LocalAppDark.current
    val japanese = isJapanese()
    // Offline inside the trip area, online elsewhere; decided from where you are or the first pin, again when the
    // maps on this phone change, and again once a position or pin comes (#266: a cold start had none, so any
    // downloaded map was picked wherever you were, until you left Nearby)
    val mapsVersion by OfflineMap.version.collectAsState()
    val at = here ?: pins.firstOrNull()?.let { it.lat to it.lng }
    val spot = MapStyleRules.rough(at)
    // Online whenever there is a connection (the offline style ends at the downloaded prefectures' edges)
    val online = rememberOnline()
    val offline = remember(mapsVersion, spot, online) {
        MapStyleRules.offline(OfflineMap.available(context), at, online) { lat, lng -> OfflineMap.covers(context, lat, lng) }
    }
    val types = LocalTypeColors.current
    val routeColor = androidx.compose.material3.MaterialTheme.colorScheme.primary.toArgb()
    // Look C, "Tile" (owner, 2026-12-31): a not-collected tile and a group's pill in the card colour (#221F2B dark,
    // white light), a group's count and edge in the gold accent (#E0B252 dark, #8A5A00 light), and a softer shadow
    // on the light map
    val tileFill = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainer.toArgb()
    val shade = if (dark) 0x73000000 else 0x40000000
    val gold = routeColor
    val customTypes = LocalCustomTypes.current
    // Each kind's slot for a group's kind colours ([MapTileLook.SLOTS]), and each slot's colour
    val customSlots = remember(customTypes) { MapTileLook.customSlots(customTypes.keys, ItemType.entries.size) }
    val slotColours = remember(customTypes, customSlots, types) {
        ItemType.entries.associate { it.ordinal to types.of(it).toArgb() } +
            customSlots.mapNotNull { (id, slot) -> customTypes[id]?.let { slot to it.color.toInt() } }
    }
    val groupLook by rememberUpdatedState(GroupLook(slotColours, tileFill, gold, shade))
    val markerPx = with(androidx.compose.ui.platform.LocalDensity.current) { (if (inCard) 26.dp else 40.dp).roundToPx() }
    // Marker bitmaps by look, kept while this map is shown; the ones added to the current style are tracked apart
    val markerCache = remember { HashMap<String, android.graphics.Bitmap>() }
    // A flat map (owner, 2026-11-08: the textures looked odd). Land is set apart from the page (owner, 2026-11-09,
    // S23 screenshot: in the page colour the search bar and sheet had no edge against the map): lighter than the
    // page in dark mode, a shade darker in light mode. Water is a plain grey a step from the land (owner, 2026-11-09:
    // the gold-tinted water "looks incredibly ugly"; the gold stays in the app, not on the map).
    val page = androidx.compose.material3.MaterialTheme.colorScheme.background
    val ink = androidx.compose.material3.MaterialTheme.colorScheme.onBackground
    // In light mode a neutral light grey: the cream page colour made the land beige, which read as yellow beside the
    // roads and gold groups (owner, 2026-11-09: "revert that to a light gray")
    val land = if (dark) androidx.compose.ui.graphics.lerp(page, ink, 0.16f) else androidx.compose.ui.graphics.Color(0xFFEDEDED)
    val landColor = land.toArgb()
    val waterColor = if (dark) androidx.compose.ui.graphics.lerp(land, ink, 0.22f).toArgb() else 0xFFD7DADD.toInt()
    // On the lighter dark-mode land the style's grey roads would vanish, so they are lifted above it
    val roads = if (dark) androidx.compose.ui.graphics.lerp(land, ink, 0.18f).toArgb() to androidx.compose.ui.graphics.lerp(land, ink, 0.32f).toArgb() else null
    // Railways as a thin muted grey a step from the land, in both themes, and a fainter dashed line in tunnels (look C,
    // owner 2026-12-31: the style's heavy black dashed line read as the loudest thing on the map)
    val railColor = androidx.compose.ui.graphics.lerp(land, ink, 0.30f).toArgb()
    val tunnelColor = androidx.compose.ui.graphics.lerp(land, ink, 0.22f).toArgb()
    val tapPin by rememberUpdatedState(onPinTap)
    val tapMap by rememberUpdatedState(onMapTap)
    val interactiveNow by rememberUpdatedState(interactive)
    val anchorNow by rememberUpdatedState(anchor)
    val reportAnchor by rememberUpdatedState(onAnchorScreen)
    fun emitAnchor(m: MapLibreMap) {
        val a = anchorNow
        reportAnchor(a?.let { m.projection.toScreenLocation(LatLng(it.first, it.second)).let { p -> androidx.compose.ui.geometry.Offset(p.x, p.y) } })
    }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }
    // A group opened by a tap, its items shown around it (owner, 2026-12-31); closed by a tap on the map or by zooming out
    var opened by remember { mutableStateOf<OpenGroup?>(null) }
    // Until the style has drawn, the map shows this colour: the page's own background, not MapLibre's light grey,
    // which flashed in dark mode when coming back to Nearby (screen recording on the Poco, 2026-11-07)
    val loadColor = landColor
    val mapView = remember {
        MapLibre.getInstance(context)
        val options = org.maplibre.android.maps.MapLibreMapOptions.createFromAttributes(context).foregroundLoadColor(loadColor).textureMode(inCard)
        MapView(context, options).apply { setBackgroundColor(loadColor); onCreate(Bundle()) }
    }
    // A group's pill is drawn when the map first asks for it: one image per set of kinds actually shown
    DisposableEffect(mapView) {
        val missing = MapView.OnStyleImageMissingListener { id ->
            val gl = groupLook
            val kinds = MapTileLook.groupColours(id) { gl.slots[it] } ?: return@OnStyleImageMissingListener
            // The style the map has now, which may be newer than the one this page last saw
            val s = map?.style ?: return@OnStyleImageMissingListener
            runCatching { s.addImage(id, MapMarkers.drawGroup(context, markerPx, kinds, gl.fill, gl.gold, gl.shade)) }
        }
        mapView.addOnStyleImageMissingListener(missing)
        onDispose { mapView.removeOnStyleImageMissingListener(missing) }
    }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> {}
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); mapView.onStop(); mapView.onDestroy() }
    }
    // The listeners added below, so a change of theme, language or maps replaces them instead of adding more (#173)
    val listeners = remember { MapListeners() }
    LaunchedEffect(mapView, dark, japanese, mapsVersion, offline) {
        val offlineStyle = if (offline) {
            MapStyleRules.loadOrNull { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { OfflineMap.styleJson(context, dark, japanese) } }
        } else null
        // Cancelled meanwhile (#266: scrolled past, or the theme changed): the newer style is the one to set
        ensureActive()
        mapView.getMapAsync { m ->
            map = m
            // MapLibre makes its view focusable (initializeMap), and its key listener zooms in on Enter's key-up. Search
            // lets go of focus on Enter's key-down, so with a hardware keyboard the key-up landed on the map and zoomed it
            // one level around the view's middle, pins and your dot pushed off screen. The map is moved by touch and the
            // app's own buttons, so it never takes key focus. Set here, after initializeMap has run
            mapView.isFocusable = false
            mapView.isFocusableInTouchMode = false
            listeners.removeFrom(m)
            listeners.move = MapLibreMap.OnCameraMoveListener { emitAnchor(m) }.also(m::addOnCameraMoveListener)
            listeners.groupIdle = MapLibreMap.OnCameraIdleListener {
                opened?.let { o -> if (!MapGroups.keepOpen(o.zoom, m.cameraPosition.zoom)) opened = null }
            }.also(m::addOnCameraIdleListener)
            memoryKey?.let { key ->
                CameraMemory.saved[key]?.let { m.cameraPosition = it }
                listeners.idle = MapLibreMap.OnCameraIdleListener { CameraMemory.saved[key] = m.cameraPosition }.also(m::addOnCameraIdleListener)
            }
            m.uiSettings.apply {
                isScrollGesturesEnabled = interactive; isZoomGesturesEnabled = interactive
                isRotateGesturesEnabled = false; isTiltGesturesEnabled = false
                // The library's credit button was 21 dp and its dialog was titled "MapLibre Android" (#152): the map
                // draws its own 48 dp button instead, top left under the search bar, opening "Map data"
                isAttributionEnabled = false; isLogoEnabled = false
            }
            val builder = offlineStyle?.let { Style.Builder().fromJson(it) } ?: Style.Builder().fromUri(if (dark) STYLE_DARK else STYLE_LIGHT)
            m.setStyle(builder) { s ->
                // Place names in one language (owner, 2026-11-07: the Japanese name belongs on the card and the
                // page, not under every map label). The online OpenFreeMap styles write "{latin}\n{nonlatin}";
                // every label that shows a name gets one name instead. Road numbers ("ref") are left alone.
                val oneName = if (japanese)
                    Expression.coalesce(Expression.get("name:ja"), Expression.get("name:nonlatin"), Expression.get("name"))
                else
                    Expression.coalesce(Expression.get("name:en"), Expression.get("name:latin"), Expression.get("name"))
                flatten(s, landColor, waterColor, roads, railColor, tunnelColor)
                s.layers.filterIsInstance<org.maplibre.android.style.layers.SymbolLayer>().forEach { layer ->
                    val tf = layer.textField.expression?.toString() ?: layer.textField.value?.toString() ?: return@forEach
                    if ("name" in tf && "ref" !in tf) layer.setProperties(PropertyFactory.textField(oneName))
                    // Road numbers: OpenStreetMap writes "8;17" where two routes share a road; show the first (#150)
                    else if ("ref" in tf && "name" !in tf) runCatching { layer.setProperties(PropertyFactory.textField(FIRST_REF)) }
                }
                // Your position's soft halo, under the pins, so it never covers a pin: 44 dp across with a fine blue
                // edge (look C, owner 2026-12-31). The dot itself is added last, above every pin and group (below)
                s.addSource(GeoJsonSource(SRC_HERE))
                s.addLayer(
                    CircleLayer(LAYER_HERE_HALO, SRC_HERE).withProperties(
                        PropertyFactory.circleRadius(Expression.literal(22f)),
                        PropertyFactory.circleColor(Expression.color(0x382A6BE0)),
                        PropertyFactory.circleStrokeWidth(Expression.literal(1f)),
                        PropertyFactory.circleStrokeColor(Expression.color(0x995B8DEB.toInt())),
                    ),
                )
                // Chosen prefectures, shaded under everything else
                s.addSource(GeoJsonSource(SRC_HIGHLIGHT))
                s.addLayer(
                    org.maplibre.android.style.layers.FillLayer(LAYER_HIGHLIGHT, SRC_HIGHLIGHT).withProperties(
                        PropertyFactory.fillColor(Expression.color(routeColor)),
                        // Each prefecture's own shade ([highlightLevel]), set on its feature
                        PropertyFactory.fillOpacity(Expression.get(HIGHLIGHT_OPACITY)),
                        PropertyFactory.fillOutlineColor(Expression.color(routeColor)),
                    ),
                )
                // The trip's line, under the pins, in the theme's primary colour
                s.addSource(GeoJsonSource(SRC_ROUTE))
                s.addLayer(
                    org.maplibre.android.style.layers.LineLayer(LAYER_ROUTE, SRC_ROUTE).withProperties(
                        PropertyFactory.lineColor(Expression.color(routeColor)),
                        PropertyFactory.lineWidth(Expression.literal(4f)),
                        PropertyFactory.lineOpacity(Expression.literal(0.85f)),
                        PropertyFactory.lineCap(org.maplibre.android.style.layers.Property.LINE_CAP_ROUND),
                        PropertyFactory.lineJoin(org.maplibre.android.style.layers.Property.LINE_JOIN_ROUND),
                    ),
                )
                // Pins as pictures (owner, 2026-11-09, option A, after Immich's map): items close together on screen
                // merge into a group with how many; each single item is its own marker. Each group also adds up
                // its items per kind slot, so its pill can show which kinds it holds (look C, owner 2026-12-31)
                val options = org.maplibre.android.style.sources.GeoJsonOptions()
                    // Groups stop after 15 (owner, 2026-12-31: a group "3" by Kawagoe station stayed one
                    // circle at close zoom; at 16 a group still covered about 40 m)
                    .withCluster(true).withClusterRadius(if (inCard) 28 else 44).withClusterMaxZoom(MapGroups.CLUSTER_MAX_ZOOM)
                for (i in 0 until MapTileLook.SLOTS) {
                    options.withClusterProperty(
                        "$SLOT_SUM$i", Expression.literal("+"),
                        Expression.switchCase(Expression.eq(Expression.get(SLOT), Expression.literal(i)), Expression.literal(1), Expression.literal(0)),
                    )
                }
                s.addSource(GeoJsonSource(SRC, options))
                // A group: a pill in the card colour with a gold edge and up to three kind colours (drawn when the map
                // asks for it, above), and its count in gold over the top half. The pill is 56 x 44 dp; a tap
                // anywhere in the 56 dp square around the finger still finds it
                s.addLayer(
                    org.maplibre.android.style.layers.SymbolLayer(LAYER_GROUP, SRC).withProperties(
                        PropertyFactory.iconImage(
                            Expression.concat(
                                Expression.literal(MapTileLook.GROUP_IMAGE),
                                *Array(MapTileLook.SLOTS) { i -> Expression.toString(Expression.min(Expression.get("$SLOT_SUM$i"), Expression.literal(1))) },
                            ),
                        ),
                        PropertyFactory.iconAllowOverlap(true), PropertyFactory.iconIgnorePlacement(true),
                        PropertyFactory.textField(Expression.toString(Expression.get("point_count_abbreviated"))),
                        // The offline pack carries its own font names; the online styles use OpenFreeMap's
                        PropertyFactory.textFont(arrayOf(if (offlineStyle != null) "NotoSans-Medium" else "Noto Sans Bold")),
                        PropertyFactory.textSize(if (inCard) 11f else 16f),
                        PropertyFactory.textColor(Expression.color(gold)),
                        // Over the pill's top half, clear of the kind colours below
                        PropertyFactory.textOffset(arrayOf(0f, -0.38f)),
                        PropertyFactory.textAllowOverlap(true), PropertyFactory.textIgnorePlacement(true),
                    ).withFilter(Expression.has("point_count")),
                )
                s.addLayer(pinLayer(LAYER, SRC).withFilter(Expression.not(Expression.has("point_count"))))
                // A group opened by a tap (owner, 2026-12-31): its items, never grouped, around where it was
                s.addSource(GeoJsonSource(SRC_OPEN))
                s.addLayer(pinLayer(LAYER_OPEN, SRC_OPEN))
                // Your position's dot, added last so it draws above every pin and group (owner, 2026-12-31, reversing
                // the earlier choice to keep it under the pins: the dot was lost under gold groups). Only this
                // callback adds layers, so nothing added later lands above it. Larger in look C (owner, 2026-12-31): a
                // 14 dp dot with a 3 dp white edge over a soft shadow, so it reads over the tiles
                s.addLayer(
                    CircleLayer(LAYER_HERE_SHADE, SRC_HERE).withProperties(
                        PropertyFactory.circleRadius(Expression.literal(11f)),
                        PropertyFactory.circleColor(Expression.color(0x73000000)),
                        PropertyFactory.circleBlur(Expression.literal(0.4f)),
                        PropertyFactory.circleTranslate(arrayOf(0f, 1f)),
                    ),
                )
                s.addLayer(
                    CircleLayer(LAYER_HERE, SRC_HERE).withProperties(
                        PropertyFactory.circleRadius(Expression.literal(7f)),
                        PropertyFactory.circleColor(Expression.color(0xFF2A6BE0.toInt())),
                        PropertyFactory.circleStrokeWidth(Expression.literal(3f)),
                        PropertyFactory.circleStrokeColor(Expression.color(AColor.WHITE)),
                    ),
                )
                style = s
            }
            // A 48 dp square around the finger, not a single point (owner, 2026-11-07: pins were hard to hit);
            // when several pins fall inside, the one nearest the finger wins
            val slop = 28f * context.resources.displayMetrics.density
            listeners.click = MapLibreMap.OnMapClickListener { point ->
                val p = m.projection.toScreenLocation(point)
                val box = android.graphics.RectF(p.x - slop, p.y - slop, p.x + slop, p.y + slop)
                val dpx = context.resources.displayMetrics.density
                val hit = m.queryRenderedFeatures(box, LAYER, LAYER_OPEN, LAYER_GROUP).minByOrNull { f ->
                    val g = f.geometry() as? Point ?: return@minByOrNull Float.MAX_VALUE
                    val s = m.projection.toScreenLocation(LatLng(g.latitude(), g.longitude()))
                    // Where the marker is drawn: items sharing a spot are pushed apart by "off" (dp)
                    val off = runCatching { f.getProperty("off").asJsonArray }.getOrNull()
                    val x = s.x + (off?.get(0)?.asFloat ?: 0f) * dpx
                    val y = s.y + (off?.get(1)?.asFloat ?: 0f) * dpx
                    (x - p.x) * (x - p.x) + (y - p.y) * (y - p.y)
                }
                val g = hit?.geometry() as? Point
                when {
                    hit == null -> { opened = null; tapMap() }
                    hit.hasProperty("point_count") && g != null -> {
                        if (!interactiveNow) { tapMap(); return@OnMapClickListener true }
                        val source = runCatching { m.style?.getSourceAs<GeoJsonSource>(SRC) }.getOrNull()
                        val expansion = runCatching { source?.getClusterExpansionZoom(hit) }.getOrNull()
                        val leaves = runCatching { source?.getClusterLeaves(hit, 500, 0)?.features() }.getOrNull().orEmpty()
                            .mapNotNull { f -> (f.geometry() as? Point)?.let { p -> f.getStringProperty("id")?.let { MapGroups.Pt(it, p.latitude(), p.longitude()) } } }
                        val zoomNow = m.cameraPosition.zoom
                        when (val tap = if (leaves.isEmpty()) MapGroups.Tap.Zoom(expansion ?: (zoomNow + 2).toInt()) else MapGroups.tapAction(leaves, zoomNow, expansion)) {
                            // Items that no zoom would split (all at one spot) open where they are (owner, 2026-12-31)
                            MapGroups.Tap.Open -> opened = OpenGroup(leaves.map { it.id }.toSet(), zoomNow)
                            // An even glide in, a little slower, so the group opening reads as one movement
                            is MapGroups.Tap.Zoom -> m.easeCamera(CameraUpdateFactory.newLatLngZoom(LatLng(g.latitude(), g.longitude()), tap.zoom.toDouble()), 650)
                        }
                    }
                    else -> tapPin(hit.getStringProperty("id"))
                }
                true
            }.also(m::addOnMapClickListener)
        }
    }
    LaunchedEffect(map, anchor) { map?.let { emitAnchor(it) } }
    // Gestures follow [interactive] as it changes: a tablet's one map stays still behind Settings and moves behind My book
    LaunchedEffect(map, interactive) {
        map?.uiSettings?.apply { isScrollGesturesEnabled = interactive; isZoomGesturesEnabled = interactive }
    }
    val cardsHave by io.github.thisisartman.collectibles.photo.CardPictures.have.collectAsState()
    val looks = remember(pins, customTypes, cardsHave, types, markerPx, tileFill, shade) {
        pins.map { p ->
            val custom = p.customTypeId?.let { customTypes[it] }
            p to MapMarkers.Look(
                picture = p.picture,
                cardCode = p.cardCode?.takeIf { it in cardsHave },
                icon = when {
                    p.type == ItemType.CUSTOM && custom != null -> customIconRes(custom.icon)
                    p.type == ItemType.PLACE -> spotIcon(p.spotKind)
                    else -> typeIcon(p.type)
                },
                ring = if (p.type == ItemType.CUSTOM && custom != null) custom.color.toInt() else types.of(p.type).toArgb(),
                collected = p.collected, sizePx = markerPx, tile = tileFill, shade = shade,
            )
        }
    }
    val addedTo = remember { java.util.WeakHashMap<Style, HashSet<String>>() }
    suspend fun ensureMarkers(s: Style, wanted: Collection<MapMarkers.Look>) {
        val added = addedTo.getOrPut(s) { HashSet() }
        val missing = wanted.filter { it.key !in added }.distinctBy { it.key }
        if (missing.isEmpty()) return
        val drawn = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            missing.associate { l -> l.key to (markerCache[l.key] ?: MapMarkers.draw(context, l).also { markerCache[l.key] = it }) }
        }
        if (!s.isFullyLoaded) return
        s.addImages(HashMap(drawn)); added += drawn.keys
    }
    fun publishMarkers(s: Style) {
        val added = addedTo[s] ?: return
        // Items on one spot never separate by zooming (Urasa's stamp hid under its Ekitag on the Poco), nor do items a
        // few metres apart look apart (Kawagoe station, owner 2026-12-31): once their group opens they sit side by side
        // around the spot. A group opened by a tap sits around its own middle, outside the grouped source. The ring keeps
        // neighbours at least 48 dp apart ([MapGroups.ring]); the tap test below reads the same offsets from "off"
        val open = opened?.ids.orEmpty()
        val (shut, shown) = looks.partition { (p, _) -> p.id !in open }
        fun pts(l: List<Pair<MapPin, MapMarkers.Look>>) = l.map { (p, _) -> MapGroups.Pt(p.id, p.lat, p.lng) }
        val placed = MapGroups.spread(pts(shut)) + MapGroups.around(pts(shown))
        fun features(l: List<Pair<MapPin, MapMarkers.Look>>) = FeatureCollection.fromFeatures(
            l.map { (p, look) ->
                val at = placed[p.id] ?: MapGroups.Placed(p.lat, p.lng, 0f, 0f)
                Feature.fromGeometry(Point.fromLngLat(at.lng, at.lat)).apply {
                    addStringProperty("id", p.id)
                    // The kind's slot, which a group adds up to show its kind colours
                    val custom = p.customTypeId?.takeIf { p.type == ItemType.CUSTOM }?.let { customSlots[it] }
                    addNumberProperty(SLOT, custom ?: p.type.ordinal)
                    // The picture once it is drawn; until then the category icon
                    addStringProperty("img", if (look.key in added) look.key else look.plain.key)
                    addStringProperty("icon", look.plain.key)
                    // Pictures and collected items draw above the rest
                    addNumberProperty("rank", (if (look.picture != null || look.cardCode != null) 2 else 0) + (if (look.collected) 1 else 0))
                    addProperty("off", com.google.gson.JsonArray().apply { add(at.dx); add(at.dy) })
                }
            },
        )
        s.publish(SRC, features(shut))
        s.publish(SRC_OPEN, features(shown))
    }
    // Pictures: drawn off the main thread, then each marker switches from its icon to its picture
    LaunchedEffect(style, looks) {
        val s = style ?: return@LaunchedEffect
        if (looks.none { it.second.picture != null || it.second.cardCode != null }) return@LaunchedEffect
        ensureMarkers(s, looks.map { it.second.plain })
        ensureMarkers(s, looks.map { it.second })
        if (style !== s) return@LaunchedEffect
        publishMarkers(s)
    }
    // A group opened or closed: its items move between the grouped source and the open one
    LaunchedEffect(style, opened) {
        val s = style ?: return@LaunchedEffect
        if (style === s && addedTo[s] != null) publishMarkers(s)
    }
    // Pins and position follow the data; the camera is placed once, around you and the nearest pins.
    // A remembered camera counts as placed (it was placed on an earlier visit)
    var placed by remember { mutableStateOf(memoryKey != null && CameraMemory.saved[memoryKey] != null) }
    var placedAt by remember { mutableStateOf(if (placed) memoryKey?.let { CameraMemory.placedAt[it] } else null) }
    LaunchedEffect(placedAt) { memoryKey?.let { k -> placedAt?.let { CameraMemory.placedAt[k] = it } } }
    var fittedRoute by remember { mutableStateOf<List<Pair<Double, Double>>>(emptyList()) }
    LaunchedEffect(style) {
        val m = map ?: return@LaunchedEffect
        if (startOnJapan && !placed && style != null) m.moveCamera(CameraUpdateFactory.newLatLngBounds(JAPAN, 0))
    }
    val hasHere = here != null
    val fitInsetPx = with(androidx.compose.ui.platform.LocalDensity.current) { bottomInset.roundToPx() }
    // The side sheet's cover on each side, added to every fit's padding (0 on phones)
    val sidePx = with(androidx.compose.ui.platform.LocalDensity.current) { sideInset.roundToPx() }
    val leftPx = if (sideLeft) sidePx else 0
    val rightPx = if (sideLeft) 0 else sidePx
    // A move to one point [t]. On a tablet the camera gets padding for what the sheet covers (beside it in landscape,
    // [bottomPx] below upright), so [t] lands mid-way across the uncovered map. Padding stays on MapLibre's camera after
    // a fit with padding, so once a tablet has used it every move sets it again, zeros included; on a phone (no sheet,
    // never padded) the move is the plain one it always was.
    var padded by remember { mutableStateOf(false) }
    fun to(t: LatLng, zoom: Double, bottomPx: Int = 0): org.maplibre.android.camera.CameraUpdate {
        if (sidePx == 0 && bottomPx == 0 && !padded) return CameraUpdateFactory.newLatLngZoom(t, zoom)
        padded = true
        return CameraUpdateFactory.newCameraPosition(
            CameraPosition.Builder().target(t).zoom(zoom).padding(leftPx.toDouble(), 0.0, rightPx.toDouble(), bottomPx.toDouble()).build(),
        )
    }
    // A trip's whole line, framed clear of a tablet's sheet (#151); on a phone (no insets) the plain fit it always was
    fun routeFit(r: List<Pair<Double, Double>>): org.maplibre.android.camera.CameraUpdate {
        val b = LatLngBounds.Builder().includes(r.map { LatLng(it.first, it.second) }).build()
        return if (leftPx == 0 && rightPx == 0 && fitInsetPx == 0) CameraUpdateFactory.newLatLngBounds(b, 60)
        else CameraUpdateFactory.newLatLngBounds(b, 60 + leftPx, 60, 60 + rightPx, 60 + fitInsetPx)
    }
    // Upright on a tablet the plan's sheet covers the map's lower part (#151): the line is framed again above it when
    // the sheet's height changes. Never on a phone, which has no inset
    LaunchedEffect(fitInsetPx) {
        val m = map ?: return@LaunchedEffect
        if (fitInsetPx > 0 && route.size >= 2) m.moveCamera(routeFit(route))
    }
    // Framed on you alone because the pins had not loaded yet: frame again once they arrive, unless you moved the map
    var framedWithoutPins by remember { mutableStateOf(false) }
    var userMoved by remember { mutableStateOf(false) }
    LaunchedEffect(map) {
        map?.addOnCameraMoveStartedListener { reason -> if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) userMoved = true }
    }
    val hasPins = pins.isNotEmpty()
    // When the onboarding lets go of the map, place it afresh: what it remembered then was the onboarding's view of
    // Japan or the world, and Nearby stayed on it after the first region loaded (#136, seen on a fresh 0.7.0 install)
    var wasHeld by remember { mutableStateOf(holdOnJapan) }
    // On a tablet's one map, only the page that held it (Nearby) lets go of it; another page simply never holds it
    var heldIn by remember { mutableStateOf(viewKey) }
    LaunchedEffect(holdOnJapan, viewKey) {
        if (holdOnJapan) { wasHeld = true; heldIn = viewKey; return@LaunchedEffect }
        if (!wasHeld || heldIn != viewKey) return@LaunchedEffect
        wasHeld = false
        memoryKey?.let { CameraMemory.saved.remove(it); CameraMemory.placedAt.remove(it) }
        placed = false; placedAt = null; framedWithoutPins = false; userMoved = false
    }

    // A tablet's one map going to another page (#309): the last page's camera is kept, this page's comes back as it
    // was; the first time, its line or its pins are framed clear of its sheet. Never on a phone (no [viewKey])
    val viewCams = remember { HashMap<String, CameraPosition>() }
    var shownView by remember { mutableStateOf(viewKey) }
    LaunchedEffect(map, viewKey) {
        val m = map ?: return@LaunchedEffect
        val was = shownView
        if (was == viewKey) return@LaunchedEffect
        shownView = viewKey
        if (was != null) viewCams[was] = m.cameraPosition
        val key = viewKey ?: return@LaunchedEffect
        // The line as it is now counts as framed, so a camera put back is not fitted to it again
        fittedRoute = route
        val saved = viewCams[key]
        if (saved != null) { m.cameraPosition = saved; placed = true; return@LaunchedEffect }
        // A view of all Japan (Catalogue, 0.8.1): there are no pins to frame, so the map would stay where the last page left it
        if (startOnJapan) { m.moveCamera(CameraUpdateFactory.newLatLngBounds(JAPAN, 0)); placed = true; return@LaunchedEffect }
        val d = context.resources.displayMetrics.density
        val focus = framing(pins, here, fitAllPins)
        when {
            route.size >= 2 -> m.moveCamera(routeFit(route))
            focus.size >= 2 -> m.moveCamera(CameraUpdateFactory.newLatLngBounds(LatLngBounds.Builder().includes(focus).build(),
                leftPx + (40 * d).toInt(), (80 * d).toInt(), rightPx + (40 * d).toInt(), fitInsetPx + (40 * d).toInt()))
            focus.size == 1 -> m.moveCamera(to(focus.first(), 13.0))
            // Nothing to frame yet: placed as usual once there is
            else -> { placed = false; fittedRoute = emptyList(); return@LaunchedEffect }
        }
        placed = true
        placedAt = here
    }
    LaunchedEffect(style, hasHere, holdOnJapan, hasPins) {
        if (!startOnJapan || holdOnJapan || style == null || !hasHere) return@LaunchedEffect
        if (placed && !(framedWithoutPins && hasPins && !userMoved)) return@LaunchedEffect
        // A short pause once the position is known, so the map doesn't jump the moment it arrives
        kotlinx.coroutines.delay(300)
        val m = map ?: return@LaunchedEffect
        val h = here ?: return@LaunchedEffect
        placed = true
        placedAt = h
        val focus = framing(pins, h, fitAllPins)
        framedWithoutPins = focus.size < 2
        // Before the pins have loaded there is only you to frame; a bounds of one point throws. The sheet covers the
        // lower part, so the frame sits above it (Poco 2026-11-08: opened at street level with nothing in view)
        val d = context.resources.displayMetrics.density
        val update = if (focus.size >= 2) CameraUpdateFactory.newLatLngBounds(LatLngBounds.Builder().includes(focus).build(),
            leftPx + (40 * d).toInt(), (140 * d).toInt(), rightPx + (40 * d).toInt(), fitInsetPx + (40 * d).toInt())
        else to(LatLng(h.first, h.second), 14.0)
        m.animateCamera(update, 1400)
    }
    LaunchedEffect(style, pins, here, route) {
        val s = style ?: return@LaunchedEffect
        val m = map ?: return@LaunchedEffect
        // Category icons first (a handful, quick), so every item shows at once; pictures follow below
        ensureMarkers(s, looks.map { it.second.plain })
        if (style !== s) return@LaunchedEffect
        publishMarkers(s)
        s.publish(SRC_HERE,
            FeatureCollection.fromFeatures(listOfNotNull(here?.let { Feature.fromGeometry(Point.fromLngLat(it.second, it.first)) })),
        )
        s.publish(SRC_ROUTE,
            FeatureCollection.fromFeatures(
                if (route.size >= 2) listOf(Feature.fromGeometry(org.maplibre.geojson.LineString.fromLngLats(route.map { Point.fromLngLat(it.second, it.first) })))
                else emptyList(),
            ),
        )
        // A trip map frames the whole line, once
        if (route.size >= 2 && route != fittedRoute) {
            placed = true
            fittedRoute = route
            m.moveCamera(routeFit(route))
            return@LaunchedEffect
        }
        // Place once, and again when you have moved far (over about 5 km) from where it was placed
        val movedFar = here != null && placedAt != null && dist2(MapPin("", placedAt!!.first, placedAt!!.second, ItemType.EKI_STAMP, false), here) > 0.0025
        if ((!placed || movedFar) && (here != null || pins.isNotEmpty()) && !(startOnJapan && !placed)) {
            placed = true
            placedAt = here
            val focus = framing(pins, here, fitAllPins)
            if (focus.size >= 2) {
                val b = LatLngBounds.Builder().includes(focus).build()
                m.moveCamera(if (sidePx == 0) CameraUpdateFactory.newLatLngBounds(b, 80) else CameraUpdateFactory.newLatLngBounds(b, 80 + leftPx, 80, 80 + rightPx, 80))
            } else {
                if (sidePx == 0 && !padded) m.cameraPosition = CameraPosition.Builder().target(focus.first()).zoom(13.0).build()
                else m.moveCamera(to(focus.first(), 13.0))
            }
        }
    }
    val insetPx = with(androidx.compose.ui.platform.LocalDensity.current) { bottomInset.roundToPx() }
    LaunchedEffect(style, highlight, highlightLevel) {
        val s = style ?: return@LaunchedEffect
        s.publish(SRC_HIGHLIGHT,
            FeatureCollection.fromFeatures(
                highlight.map { p ->
                    Feature.fromGeometry(
                        org.maplibre.geojson.MultiPolygon.fromLngLats(p.rings.map { ring -> listOf(ring.map { (x, y) -> Point.fromLngLat(x, y) }) }),
                    ).apply { addNumberProperty(HIGHLIGHT_OPACITY, highlightOpacity(highlightLevel[p.code])) }
                },
            ),
        )
    }
    LaunchedEffect(style, highlight, insetPx) {
        val m = map ?: return@LaunchedEffect
        if (style == null) return@LaunchedEffect
        // Fit what is chosen (or all of Japan) into the space above the sheet
        if (startOnJapan && !placed && frameHighlight) {
            // Framed by each prefecture's main outline: Tokyo's islands reach 24.7°N and would frame most of Japan
            val pts = highlight.flatMap { it.mainRing() }.map { (x, y) -> LatLng(y, x) }
            val bounds = if (pts.size >= 2) LatLngBounds.Builder().includes(pts).build() else JAPAN
            m.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, leftPx + 40, 140, rightPx + 40, insetPx + 40), 600)
        }
    }
    // A fit asked for before the map is ready runs once it is (Nearby opening on a trip, Poco 2026-12-09)
    var fitDone by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    LaunchedEffect(fitTick, map) {
        if (fitTick == 0 || fitTick == fitDone) return@LaunchedEffect
        val m = map ?: return@LaunchedEffect
        fitDone = fitTick
        // Pins at one place fit as one point, not a box of no size (trial 0.8.2, S24 F6.1)
        val pts = framing(pins, null, all = true)
        when {
            // Room for the search bar above and the sheet's top edge below, so no pin sits under either
            pts.size >= 2 -> {
                val d = context.resources.displayMetrics.density
                // Above whatever covers the map's lower part (the onboarding picker's sheet, #81)
                m.animateCamera(CameraUpdateFactory.newLatLngBounds(LatLngBounds.Builder().includes(pts).build(),
                    leftPx + (40 * d).toInt(), (130 * d).toInt(), rightPx + (40 * d).toInt(), maxOf((60 * d).toInt(), insetPx + (40 * d).toInt())), 700)
            }
            pts.size == 1 -> m.animateCamera(to(pts.first(), 15.0, bottomPx = if (padMoves) insetPx else 0), 700)
        }
    }
    LaunchedEffect(recenter) {
        if (recenter == 0) return@LaunchedEffect
        val m = map ?: return@LaunchedEffect
        val h = here ?: return@LaunchedEffect
        // In the middle of the map you can see: above the sheet, beside it sideways (owner, 2026-12-01)
        m.animateCamera(to(LatLng(h.first, h.second), 15.0, fitInsetPx), 600)
    }
    // A place opened in the tablet's sheet: to it, at street level or closer, mid-way across the uncovered map (above
    // the sheet upright). Waits for the style, so a place open across a turn of the tablet is shown again
    LaunchedEffect(focusOn, style) {
        val f = focusOn ?: return@LaunchedEffect
        val m = map ?: return@LaunchedEffect
        if (style == null) return@LaunchedEffect
        val zoom = maxOf(m.cameraPosition.zoom, 15.0)
        // A visible pan to the place, quick but not a jump (owner, 2026-12-01: "panning to that place really fast, but
        // pan"): ease, which slides the map across, rather than the 600 ms fly that read as a cut
        m.easeCamera(to(LatLng(f.first, f.second), zoom, bottomPx = fitInsetPx), 900)
    }
    // A place from search: a station close up, a city or prefecture fitted, in the part of the map left uncovered. Once
    // per tick, so a change of style or theme does not pull the map back to it
    var goDone by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    LaunchedEffect(goTo, style) {
        val g = goTo ?: return@LaunchedEffect
        val m = map ?: run { onLog?.invoke("Move ${g.tick}: no map yet"); return@LaunchedEffect }
        if (style == null) { onLog?.invoke("Move ${g.tick}: waiting for the map style"); return@LaunchedEffect }
        if (g.tick == goDone) return@LaunchedEffect
        // Counts as placed and moved by hand, so a position arriving later does not fly the map back to you
        placed = true; placedAt = here; userMoved = true
        // The search list and the keyboard close as the place is picked: the map gets its full height back first, so
        // the fit is worked out on the map as it will be seen
        kotlinx.coroutines.delay(350)
        goDone = g.tick
        val go = g.go
        val d = context.resources.displayMetrics.density
        val w = mapView.width; val h = mapView.height
        val cb = { what: String -> object : MapLibreMap.CancelableCallback {
            override fun onCancel() { onLog?.invoke("Move ${g.tick} ($what) cancelled, map $w x $h") }
            override fun onFinish() { onLog?.invoke("Move ${g.tick} ($what) done") }
        } }
        if (go.zoom != null) {
            val p = MapFit.clamp(w, h, leftPx, 0, rightPx, fitInsetPx)
            if (p.any { it != 0 }) padded = true
            m.animateCamera(
                CameraUpdateFactory.newCameraPosition(
                    CameraPosition.Builder().target(LatLng(go.lat, go.lng)).zoom(go.zoom)
                        .padding(p[0].toDouble(), p[1].toDouble(), p[2].toDouble(), p[3].toDouble()).build(),
                ),
                900, cb("point"),
            )
        } else {
            // Clear of the search bar above and the sheet below, never more than the map leaves room for
            val p = MapFit.clamp(w, h, leftPx + (40 * d).toInt(), (130 * d).toInt(), rightPx + (40 * d).toInt(), maxOf((60 * d).toInt(), fitInsetPx + (40 * d).toInt()))
            val bounds = LatLngBounds.from(go.north, go.east, go.south, go.west)
            val fit = runCatching { CameraUpdateFactory.newLatLngBounds(bounds, p[0], p[1], p[2], p[3]) }.getOrNull()
            // A box MapLibre can't fit at all still moves the map: to its middle at town level
            if (fit != null && m.getCameraForLatLngBounds(bounds, p) != null) m.animateCamera(fit, 900, cb("box"))
            else {
                onLog?.invoke("Move ${g.tick}: box not fitted on a $w x $h map, centred instead")
                m.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(go.lat, go.lng), PlaceSearch.SPOT_ZOOM - 1), 900, cb("centre"))
            }
        }
    }
    androidx.compose.foundation.layout.Box(modifier) {
        AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize(), update = { v -> if (description != null) v.contentDescription = description })
        if (interactive && !inCard) MapCreditsButton(Modifier.align(androidx.compose.ui.Alignment.TopStart).padding(start = 4.dp, top = 116.dp))
    }
}

/** Cameras kept while the app runs, by map name, so going to another page and back does not move the map. */
private object CameraMemory {
    val saved = mutableMapOf<String, CameraPosition>()
    val placedAt = mutableMapOf<String, Pair<Double, Double>>()
}

private fun dist2(p: MapPin, h: Pair<Double, Double>) = (p.lat - h.first).let { it * it } + (p.lng - h.second).let { it * it }

/** About 110 km, as a squared distance in degrees: farther than this, your position is left out of the first frame. */
private const val FAR_DEG2 = 1.0

/**
 * What the camera frames first: you and your nearest pins; or every pin when the map shows your finds, when your
 * position isn't known, or when the nearest pin is far away. Framing you with pins in another country showed the
 * whole world (#136).
 */
internal fun framing(pins: List<MapPin>, here: Pair<Double, Double>?, all: Boolean): List<LatLng> {
    val f = framingPoints(pins, here, all)
    // Points all at one place (a station's stamp and Ekitag share a spot) framed as a box of no size zoom in past the
    // deepest map level: a grey map with pins on it (trial 0.8.2, S24 F6.1). Framed as one point, at the usual zoom
    if (f.size < 2) return f
    val latSpan = f.maxOf { it.latitude } - f.minOf { it.latitude }
    val lngSpan = f.maxOf { it.longitude } - f.minOf { it.longitude }
    if (latSpan >= ONE_PLACE_DEG || lngSpan >= ONE_PLACE_DEG) return f
    return listOf(LatLng((f.maxOf { it.latitude } + f.minOf { it.latitude }) / 2, (f.maxOf { it.longitude } + f.minOf { it.longitude }) / 2))
}

/** Points closer together than this (about 200 m) are one place to frame. */
private const val ONE_PLACE_DEG = 0.002

private fun framingPoints(pins: List<MapPin>, here: Pair<Double, Double>?, all: Boolean): List<LatLng> {
    val every = pins.map { LatLng(it.lat, it.lng) }
    if (here == null) return every
    val me = LatLng(here.first, here.second)
    if (pins.isEmpty()) return listOf(me)
    if (all) return every
    val near = pins.sortedBy { dist2(it, here) }.take(8)
    return if (dist2(near.first(), here) > FAR_DEG2) every else near.map { LatLng(it.lat, it.lng) } + me
}

private fun colorHex(c: Color) = String.format("#%06X", c.toArgb() and 0xFFFFFF)

private const val SRC = "items"
/** From this zoom (street level) markers show their picture; below it, the category icon. */
private const val PICTURE_ZOOM = 14f
private const val LAYER = "items-pins"
private const val LAYER_GROUP = "items-groups"
/** Each item's kind slot, and each group's sum per slot ([MapTileLook.SLOTS]). */
private const val SLOT = "slot"
private const val SLOT_SUM = "k"
/** A group opened by a tap: its items, never grouped (owner, 2026-12-31). */
private const val SRC_OPEN = "items-open"
private const val LAYER_OPEN = "items-open-pins"
private const val SRC_HERE = "here"
private const val SRC_ROUTE = "route"
private const val LAYER_ROUTE = "route-line"
private const val LAYER_HERE = "here-dot"
private const val LAYER_HERE_HALO = "here-halo"
private const val LAYER_HERE_SHADE = "here-shade"
private const val STYLE_LIGHT = "https://tiles.openfreemap.org/styles/liberty"
private const val STYLE_DARK = "https://tiles.openfreemap.org/styles/dark"

/** The four main islands and Okinawa's north, for the map-first start (#81). */
private const val SRC_HIGHLIGHT = "meguri-highlight"
private const val LAYER_HIGHLIGHT = "meguri-highlight-fill"
private const val HIGHLIGHT_OPACITY = "opacity"

/**
 * A shaded prefecture's fill (#300): the usual 0.28 when no level is given; with one, from faint at 0 to the usual
 * shade at 1, so a region downloading fills in on the map as it goes.
 */
internal fun highlightOpacity(level: Float?): Float =
    if (level == null) 0.28f else 0.06f + 0.22f * level.coerceIn(0f, 1f)

private val JAPAN: LatLngBounds = LatLngBounds.Builder().include(LatLng(30.0, 129.3)).include(LatLng(45.6, 146.0)).build()

/**
 * One flat look for every map source (OpenFreeMap online, Protomaps offline): hill shading, land cover textures,
 * parks, woods and buildings off; land and water in two flat colours. Roads and labels stay as the style draws them.
 */
private fun flatten(s: Style, land: Int, water: Int, roads: Pair<Int, Int>?, rail: Int, tunnel: Int) {
    // roads = (minor, major) colours; casings and road tunnels keep the style's own darker colours as outlines
    val major = Regex("highway|motorway|major|trunk|primary|link")
    val hide = Regex("hillshade|landcover|landuse|park|wood|forest|grass|scrub|wetland|sand|glacier|ice|building|aeroway|pitch|cemetery|military|zoo|hospital|school|beach|farmland|orchard|vineyard")
    // Railway layers: "railway", "roads_rail", "tunnel_railway" and the like, not "trail"
    val railway = Regex("(^|[_\\-])rail")
    val tunnelCopies = ArrayList<Pair<String, org.maplibre.android.style.layers.LineLayer>>()
    s.layers.forEach { l ->
        val id = l.id.lowercase()
        when {
            // Railways (look C, owner 2026-12-31): a thin solid grey line, dashed only in tunnels. The style's own
            // dashed overlays and cross-hatching go; a layer that mixes tunnels in (the offline pack's one rail
            // layer) keeps the open-air track and gets a dashed copy for its tunnels
            l is org.maplibre.android.style.layers.LineLayer && railway.containsMatchIn(id) -> when {
                "dash" in id || "hatch" in id -> l.setProperties(PropertyFactory.visibility(org.maplibre.android.style.layers.Property.NONE))
                "tunnel" in id -> railLine(l, tunnel, dashed = true)
                else -> {
                    // In the layer's own filter syntax: MapLibre reads a filter mixing old and new syntax as old,
                    // and its new parts then fail ([MapStyleRules.railFilters])
                    val old = runCatching { l.filter?.let { com.google.gson.Gson().toJsonTree(it.toArray()) } }.getOrNull()
                    val (open, under) = MapStyleRules.railFilters(old)
                    val copy = org.maplibre.android.style.layers.LineLayer(l.id + "-tunnel", l.sourceId).apply {
                        sourceLayer = l.sourceLayer
                        runCatching { setFilter(Expression.raw(under)) }
                        minZoom = l.minZoom; maxZoom = l.maxZoom
                        railLine(this, tunnel, dashed = true)
                    }
                    // A filter that did not take leaves the copy unfiltered, which would draw every road as rail
                    if (runCatching { copy.filter }.getOrNull() != null) tunnelCopies += l.id to copy
                    runCatching { l.setFilter(Expression.raw(open)) }
                    railLine(l, rail, dashed = false)
                }
            }
            // Shaded relief: a hillshade layer (Protomaps) or a raster image (OpenFreeMap's natural_earth)
            l is org.maplibre.android.style.layers.HillshadeLayer || l is org.maplibre.android.style.layers.RasterLayer ->
                l.setProperties(PropertyFactory.visibility(org.maplibre.android.style.layers.Property.NONE))
            l is org.maplibre.android.style.layers.BackgroundLayer -> l.setProperties(PropertyFactory.backgroundColor(land))
            l is org.maplibre.android.style.layers.FillLayer && (id == "earth" || id.startsWith("earth") || id == "land") ->
                l.setProperties(PropertyFactory.fillColor(land), PropertyFactory.fillPattern(Expression.literal("")))
            l is org.maplibre.android.style.layers.FillLayer && "water" in id -> l.setProperties(PropertyFactory.fillColor(water), PropertyFactory.fillOpacity(1f))
            l is org.maplibre.android.style.layers.LineLayer && "water" in id -> l.setProperties(PropertyFactory.lineColor(water))
            roads != null && l is org.maplibre.android.style.layers.LineLayer && ("road" in id || "street" in id || "transportation" in id || "highway" in id) &&
                "casing" !in id && "tunnel" !in id && "rail" !in id && "path" !in id ->
                l.setProperties(PropertyFactory.lineColor(if (major.containsMatchIn(id)) roads.second else roads.first))
            hide.containsMatchIn(id) && (l is org.maplibre.android.style.layers.FillLayer || l is org.maplibre.android.style.layers.FillExtrusionLayer || l is org.maplibre.android.style.layers.LineLayer) ->
                l.setProperties(PropertyFactory.visibility(org.maplibre.android.style.layers.Property.NONE))
            // Shops, restaurants and other points of interest, and house numbers (owner, 2026-12-01: "KFC, McDonalds
            // etc." aren't needed). Towns, roads and water keep their names; Meguri's own pins mark what you collect
            l is org.maplibre.android.style.layers.SymbolLayer && ("poi" in id || "address" in id || "housenum" in id) && !Regex("transit|station|rail").containsMatchIn(id) ->
                l.setProperties(PropertyFactory.visibility(org.maplibre.android.style.layers.Property.NONE))
        }
    }
    tunnelCopies.forEach { (above, layer) -> runCatching { s.addLayerAbove(layer, above) } }
}

/** A railway line: thin, in [colour], solid or (in a tunnel) dashed. */
private fun railLine(l: org.maplibre.android.style.layers.LineLayer, colour: Int, dashed: Boolean) {
    l.setProperties(
        PropertyFactory.lineColor(colour),
        PropertyFactory.lineOpacity(1f),
        PropertyFactory.lineWidth(
            Expression.interpolate(Expression.exponential(1.4f), Expression.zoom(),
                Expression.stop(8, 0.5f), Expression.stop(14, 1.2f), Expression.stop(18, 2.2f)),
        ),
        // A dash with no gap is a solid line: the style's own dashes have to be replaced, not removed
        PropertyFactory.lineDasharray(if (dashed) arrayOf(2f, 3f) else arrayOf(1f, 0f)),
    )
}

/** The map's credits (#152): OpenStreetMap's data and the tiles, one tap away on every full map, at 48 dp. */
@Composable
private fun MapCreditsButton(modifier: Modifier) {
    var open by remember { mutableStateOf(false) }
    val context = LocalContext.current
    androidx.compose.material3.IconButton(onClick = { open = true }, modifier = modifier) {
        androidx.compose.material3.Icon(
            androidx.compose.material.icons.Icons.Outlined.Info,
            contentDescription = androidx.compose.ui.res.stringResource(io.github.thisisartman.collectibles.R.string.map_credits_title),
            tint = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (open) androidx.compose.material3.AlertDialog(
        onDismissRequest = { open = false },
        title = { androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(io.github.thisisartman.collectibles.R.string.map_credits_title)) },
        text = {
            androidx.compose.foundation.layout.Column {
                listOf(
                    "© OpenStreetMap contributors" to "https://www.openstreetmap.org/copyright",
                    "OpenFreeMap" to "https://openfreemap.org",
                    "Protomaps" to "https://protomaps.com",
                ).forEach { (name, url) ->
                    androidx.compose.material3.TextButton(onClick = { openLink(context, url) }, modifier = Modifier.heightIn(min = 48.dp)) {
                        androidx.compose.material3.Text(name)
                    }
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = { open = false }) {
                androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(android.R.string.ok))
            }
        },
    )
}

/** A road's number up to the first ";" ("8;17" shows 8), for road number labels (#150). */
private val FIRST_REF: Expression = Expression.raw(
    """["let", "r", ["to-string", ["get", "ref"]], ["case", [">=", ["index-of", ";", ["var", "r"]], 0], """ +
        """["slice", ["var", "r"], 0, ["index-of", ";", ["var", "r"]]], ["var", "r"]]]""",
)

/** The map listeners [MeguriMap] adds, kept so each style change removes the last set before adding its own (#173). */
private class MapListeners {
    var move: MapLibreMap.OnCameraMoveListener? = null
    var idle: MapLibreMap.OnCameraIdleListener? = null
    var click: MapLibreMap.OnMapClickListener? = null
    var groupIdle: MapLibreMap.OnCameraIdleListener? = null
    fun removeFrom(m: MapLibreMap) {
        move?.let(m::removeOnCameraMoveListener); idle?.let(m::removeOnCameraIdleListener); click?.let(m::removeOnMapClickListener)
        groupIdle?.let(m::removeOnCameraIdleListener)
        move = null; idle = null; click = null; groupIdle = null
    }
}

/** What a group's pill is drawn with: each kind slot's colour, the card colour, the gold edge and the shadow. */
private data class GroupLook(val slots: Map<Int, Int>, val fill: Int, val gold: Int, val shade: Int)

/** A group opened by a tap: its items' ids, and the zoom it was opened at. */
private data class OpenGroup(val ids: Set<String>, val zoom: Double)

/** Pins as pictures, the same for grouped items and for a group opened by a tap. */
private fun pinLayer(id: String, source: String) = org.maplibre.android.style.layers.SymbolLayer(id, source).withProperties(
    // Zoomed out, the category icon; from street level (14), the picture (owner, 2026-11-10: card
    // photos are unreadable zoomed out, and pictures swapping in late made group taps look janky)
    PropertyFactory.iconImage(
        Expression.step(Expression.zoom(), Expression.get("icon"), Expression.stop(PICTURE_ZOOM, Expression.get("img"))),
    ),
    PropertyFactory.iconAllowOverlap(true), PropertyFactory.iconIgnorePlacement(true),
    PropertyFactory.iconOffset(Expression.get("off")),
    PropertyFactory.symbolSortKey(Expression.get("rank")),
)

/**
 * Puts [features] into this style's GeoJSON source [id], or does nothing when the style was replaced or is still
 * loading. MapLibre throws "Calling getSourceAs when a newer style is loading/has loaded" on a stale style: tapping
 * My book while it was open reloaded the map under a pin update that was still drawing pictures, and the app
 * crashed (#243, S23 log 2026-11-29, 0.7.1 and 0.7.2).
 */
private fun Style.publish(id: String, features: FeatureCollection) {
    if (!isFullyLoaded) return
    try {
        getSourceAs<GeoJsonSource>(id)?.setGeoJson(features)
    } catch (e: IllegalStateException) {
        android.util.Log.w("Map", "Skipped an update to $id: the map's style changed (${e.message})")
    }
}
