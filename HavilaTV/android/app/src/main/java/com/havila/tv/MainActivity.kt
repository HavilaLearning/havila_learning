package com.havila.tv

import android.app.Activity
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import coil.compose.AsyncImage
import kotlinx.coroutines.android.awaitFrame
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Bg = Color(0xFF070B12)
private val Surface = Color(0xFF111923)
private val CardBorder = Color(0xFF1F4A8F)
private val CardColor = Color(0xFF0F2A5C)
private val CardFocus = Color(0xFF16346F)
private val NavyTop = Color(0xFF0C2350)
private val NavyBottom = Color(0xFF070D1C)
private val Ink = Color(0xFF10151C)
private val White = Color(0xFFF5F7FA)
private val Muted = Color(0xFFAEB8CC)
private val GoldStart = Color(0xFFF2C14E)
private val GoldEnd = Color(0xFFD99A22)
private val FocusGold = Color(0xFFFFD76A)
private val LiveRed = Color(0xFFFF5C5C)

private const val PREFS = "havila_tv_prefs"
private const val FAVORITES_KEY = "favorite_channel_ids"

private val featuredMozambiqueIds = listOf(
    "tvm-mozambique",
    "tv-mana-mocambique",
    "reino-infantil",
    "tv-vitoria",
    "tva-mocambique"
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).hide(WindowInsetsCompat.Type.systemBars())
        setContent { HavilaTvHome() }
    }
}

@Composable
private fun HavilaTvHome() {
    val context = LocalContext.current
    var selectedMenu by remember { mutableStateOf(0) }
    var selectedCategoryIndex by remember { mutableStateOf(0) }
    var showExitDialog by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var clock by remember { mutableStateOf(currentTime()) }
    val menuRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        awaitFrame()
        runCatching { menuRequester.requestFocus() }
        while (true) { clock = currentTime(); kotlinx.coroutines.delay(30_000) }
    }

    BackHandler {
        when {
            showSearch -> showSearch = false
            selectedMenu == 0 -> showExitDialog = true
            else -> selectedMenu = 0
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(Bg)) {
        val compact = maxWidth < 1100.dp
        val sidebarWidth = if (compact) 190.dp else (maxWidth * 0.15f).coerceIn(210.dp, 250.dp)
        val contentPadding = if (compact) 16.dp else (maxWidth * 0.018f).coerceIn(20.dp, 32.dp)
        val topBarHeight = (maxHeight * 0.07f).coerceIn(46.dp, 60.dp)
        val heroHeight = (maxHeight * 0.30f).coerceIn(170.dp, 260.dp)

        Row(Modifier.fillMaxSize()) {
            SideBar(selectedMenu, menuRequester, { selectedMenu = it }, sidebarWidth)
            Column(Modifier.weight(1f).fillMaxHeight()) {
                TopActions(clock, topBarHeight, contentPadding, { showSearch = true }, { selectedMenu = 4 })
                if (selectedMenu == 0) Hero(Modifier.fillMaxWidth().height(heroHeight), contentPadding) else Spacer(Modifier.height(6.dp))
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    DashboardContent(context, menuRequester, selectedMenu, selectedCategoryIndex) { index ->
                        selectedCategoryIndex = index
                        selectedMenu = 2
                    }
                }
            }
        }
    }

    if (showSearch) SearchDialog(context) { showSearch = false }

    if (showExitDialog) AlertDialog(
        onDismissRequest = { showExitDialog = false },
        title = { Text("Sair da Havila TV", fontWeight = FontWeight.Bold) },
        text = { Text("Deseja realmente sair da aplicação?") },
        confirmButton = { TextButton(onClick = { showExitDialog = false; (context as? Activity)?.finish() }) { Text("Sair") } },
        dismissButton = { TextButton(onClick = { showExitDialog = false }) { Text("Cancelar") } }
    )
}

private fun currentTime(): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())

private fun Modifier.tvAction(onSelect: () -> Unit): Modifier = this.focusable().onKeyEvent { event ->
    val key = event.nativeKeyEvent
    if (key.action == android.view.KeyEvent.ACTION_DOWN && key.repeatCount == 0 &&
        (key.keyCode == android.view.KeyEvent.KEYCODE_DPAD_CENTER || key.keyCode == android.view.KeyEvent.KEYCODE_ENTER)) {
        onSelect(); true
    } else false
}
@Composable
private fun ChannelTile(
    channel: Channel,
    context: Context,
    modifier: Modifier = Modifier,
    firstRequester: FocusRequester? = null,
    isFirst: Boolean = false,
    focusLeftTo: FocusRequester? = null
) {
    var focused by remember { mutableStateOf(false) }
    val isFavorite = rememberFavoriteState(channel.id)
    val shape = RoundedCornerShape(6.dp)

    Box(
        modifier
            .aspectRatio(16f / 9f)
            .graphicsLayer {
                scaleX = if (focused) 1.06f else 1f
                scaleY = if (focused) 1.06f else 1f
            }
            .shadow(if (focused) 16.dp else 0.dp, shape, clip = false)
            .clip(shape)
            .background(Color.White)
            .border(if (focused) 3.dp else 0.dp, if (focused) FocusGold else Color.Transparent, shape)
            .onFocusChanged { focused = it.isFocused }
            .then(if (focusLeftTo != null) Modifier.focusProperties { left = focusLeftTo } else Modifier)
            .then(if (isFirst && firstRequester != null) Modifier.focusRequester(firstRequester) else Modifier)
            .tvAction { if (hasPlayableSource(channel)) openChannel(context, channel) }
            .padding(8.dp)
    ) {
        ChannelLogo(channel, Modifier.fillMaxSize())

        if (focused) {
            Text(
                channel.name,
                color = Ink,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(Color.White.copy(alpha = .92f))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
            IconButton(
                onClick = { FavoritesStore.toggle(context, channel.id) },
                modifier = Modifier.align(Alignment.TopEnd).size(34.dp)
            ) {
                Icon(
                    if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    "Favorito",
                    tint = if (isFavorite) LiveRed else Ink
                )
            }
        }
    }
}
@Composable
private fun SideBar(selected: Int, requester: FocusRequester, onSelected: (Int) -> Unit, width: Dp) {
    val items = listOf(
        Icons.Default.Home to "Início",
        Icons.Default.Tv to "Canais",
        Icons.Default.GridView to "Categorias",
        Icons.Default.FavoriteBorder to "Favoritos",
        Icons.Default.Settings to "Configurações"
    )
    Column(Modifier.width(width).fillMaxHeight().background(Color(0xFF050B14)).border(1.dp, Color(0xFF1E2A39)), horizontalAlignment = Alignment.CenterHorizontally) {
        Logo(); Spacer(Modifier.height(16.dp))
        items.forEachIndexed { index, item -> MenuItem(index, item.first, item.second, selected == index, requester, onSelected) }
    }
}

@Composable
private fun MenuItem(index: Int, icon: ImageVector, label: String, active: Boolean, requester: FocusRequester, onSelected: (Int) -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Row(Modifier.then(if (index == 0) Modifier.focusRequester(requester) else Modifier).fillMaxWidth().height(60.dp).padding(horizontal = 6.dp, vertical = 2.dp).clip(RoundedCornerShape(0.dp, 14.dp, 14.dp, 0.dp)).background(if (active) Brush.horizontalGradient(listOf(GoldStart, GoldEnd)) else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))).onFocusChanged { focused = it.isFocused }.border(if (focused) 2.dp else 0.dp, if (focused) FocusGold else Color.Transparent, RoundedCornerShape(14.dp)).tvAction { onSelected(index) }, verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, label, tint = if (active) Color(0xFF10151C) else White.copy(alpha = .82f), modifier = Modifier.padding(start = 16.dp).width(26.dp))
        Text(label, color = if (active) Color(0xFF10151C) else White.copy(alpha = .9f), fontSize = 15.sp, maxLines = 1, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.padding(start = 11.dp, end = 8.dp))
    }
}


@Composable
private fun Logo() {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .width(30.dp)
                    .height(24.dp)
                    .border(2.dp, GoldStart, RoundedCornerShape(6.dp))
            )

            Text(
                "HAVILA",
                color = White,
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(start = 6.dp)
            )

            Text(
                "TV",
                color = GoldStart,
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(start = 4.dp)
            )
        }

        Text(
            "Boa Informação. Bons Valores. Para Toda a Família.",
            color = Muted,
            fontSize = 9.sp,
            maxLines = 2,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp)
        )
    }
}

@Composable
private fun TopActions(time: String, height: Dp, horizontalPadding: Dp, onSearch: () -> Unit, onSettings: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(height).padding(horizontal = horizontalPadding),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically
    ) {
        SearchPill(onSearch)
        Spacer(Modifier.width(18.dp))
        Row(Modifier.tvAction(onSettings), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Settings, "Configurações", tint = White, modifier = Modifier.width(23.dp))
            Text("Configurações", color = White, fontSize = 14.sp, modifier = Modifier.padding(start = 6.dp, end = 20.dp))
        }
        Text(time, color = White, fontSize = 16.sp)
    }
}

@Composable
private fun SearchPill(onSearch: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Row(
        Modifier
            .width(260.dp)
            .height(42.dp)
            .clip(RoundedCornerShape(50))
            .background(Surface)
            .border(if (focused) 2.dp else 1.dp, if (focused) FocusGold else CardBorder, RoundedCornerShape(50))
            .onFocusChanged { focused = it.isFocused }
            .tvAction(onSearch)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Default.Search, null, tint = Muted, modifier = Modifier.size(18.dp))
        Text("Pesquisar canais", color = Muted, fontSize = 14.sp, modifier = Modifier.padding(start = 10.dp))
    }
}
@Composable
private fun HeroCaption(title: String, modifier: Modifier = Modifier) {
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(Color(0xB3070B12))
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(8.dp).clip(RoundedCornerShape(50)).background(GoldStart))
        Text("MOÇAMBIQUE", color = GoldStart, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 8.dp))
        Text(title, color = White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 10.dp))
    }
}
@Composable
private fun Hero(modifier: Modifier = Modifier, horizontalPadding: Dp) {
    var currentIndex by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(4_000); currentIndex = (currentIndex + 1) % heroSlides.size } }
    val slide = heroSlides[currentIndex]
    Box(modifier.clip(RoundedCornerShape(0.dp, 0.dp, 14.dp, 14.dp))) {
        Crossfade(targetState = slide, animationSpec = tween(900), label = "hero-background") { activeSlide -> Image(painter = painterResource(id = activeSlide.imageRes), contentDescription = activeSlide.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Bg.copy(alpha = .98f), Bg.copy(alpha = .78f), Bg.copy(alpha = .30f), Color.Transparent))))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent, Bg.copy(alpha = .48f)))))
        HeroCaption(slide.title, Modifier.align(Alignment.BottomStart).padding(start = horizontalPadding, bottom = 14.dp))
        Row(Modifier.align(Alignment.BottomEnd).padding(end = horizontalPadding, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) { heroSlides.forEachIndexed { index, _ -> Box(Modifier.width(if (index == currentIndex) 16.dp else 5.dp).height(5.dp).clip(RoundedCornerShape(50)).background(if (index == currentIndex) FocusGold else White.copy(alpha = .45f))) } }
    }
}

@Composable
private fun DashboardContent(context: Context, menuRequester: FocusRequester, selectedMenu: Int, selectedCategoryIndex: Int, onCategorySelected: (Int) -> Unit) {
    when (selectedMenu) { 0 -> HomeContent(context, menuRequester, onCategorySelected); 1 -> ChannelContent(context, menuRequester); 2 -> CategoryContent(context, menuRequester, selectedCategoryIndex); 3 -> FavoritesContent(context); 4 -> SettingsContent() }
}

@Composable
private fun HomeContent(context: Context, menuRequester: FocusRequester, onCategorySelected: (Int) -> Unit) {
    val featuredChannels = remember {
        featuredMozambiqueIds
            .mapNotNull { id -> ChannelRepository.channels.firstOrNull { it.id == id } }
            .filter(::hasPlayableSource)
    }
    Column(Modifier.fillMaxSize().padding(start = 20.dp, top = 8.dp)) {
        SectionTitle("PRINCIPAIS CANAIS DE MOÇAMBIQUE")
        LazyRow(
            Modifier.fillMaxWidth().focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(end = 20.dp)
        ) {
            items(featuredChannels, key = { it.id }) { channel ->
                FeaturedChannelCard(channel, context, menuRequester)
            }
        }

        Spacer(Modifier.height(16.dp))
        SectionTitle("CATEGORIAS")
        LazyRow(
            Modifier.fillMaxWidth().focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(end = 20.dp)
        ) {
            itemsIndexed(categoryDefinitions, key = { _, c -> c.name }) { index, category ->
                CategoryCard(
                    category = category,
                    selected = false,
                    onSelect = { onCategorySelected(index) },
                    menuRequester = menuRequester
                )
            }
        }
    }
}

@Composable
private fun ChannelContent(context: Context, menuRequester: FocusRequester) {
    val channels = remember { ChannelRepository.channels.filter(::hasPlayableSource) }
    val firstChannelRequester = remember { FocusRequester() }
    LaunchedEffect(channels) { awaitFrame(); awaitFrame(); runCatching { if (channels.isNotEmpty()) firstChannelRequester.requestFocus() } }
    Column(Modifier.fillMaxSize().padding(start = 20.dp, top = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { SectionTitle("TODOS OS CANAIS"); Spacer(Modifier.width(10.dp)); Text("${channels.size} canais", color = Muted, fontSize = 12.sp) }
        LazyVerticalGrid(columns = GridCells.Adaptive(minSize = 170.dp), modifier = Modifier.fillMaxSize().focusGroup(), contentPadding = PaddingValues(top = 2.dp, bottom = 20.dp, end = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { items(channels, key = { it.id }) { channel -> ChannelGridCard(channel, context, firstChannelRequester, channel.id == channels.firstOrNull()?.id) } }
    }
}
@Composable
private fun ScreenBackground(
    imageRes: Int,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(modifier.fillMaxSize()) {
        Crossfade(targetState = imageRes, animationSpec = tween(900), label = "screen-background") { res ->
            Image(
                painter = painterResource(id = res),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    listOf(
                        Bg.copy(alpha = .35f),
                        Bg.copy(alpha = .72f),
                        Bg.copy(alpha = .92f)
                    )
                )
            )
        )
        content()
    }
}
@Composable
private fun CategoryContent(context: Context, menuRequester: FocusRequester, initialCategoryIndex: Int) {
    var selectedCategoryIndex by remember(initialCategoryIndex) { mutableStateOf(initialCategoryIndex.coerceIn(0, categoryDefinitions.lastIndex)) }
    var selectedSubcategory by remember(selectedCategoryIndex) { mutableStateOf(categoryDefinitions[selectedCategoryIndex].subcategories.first()) }
    val category = categoryDefinitions[selectedCategoryIndex]
    val channels = remember(category.name, selectedSubcategory) { channelsFor(category.name, selectedSubcategory) }
    val firstChannelRequester = remember(category.name, selectedSubcategory) { FocusRequester() }
    val backgrounds = remember(category.name) { categoryBackgrounds(category) }
    var backgroundIndex by remember(category.name) { mutableIntStateOf(0) }

    LaunchedEffect(category.name, backgrounds) {
        while (backgrounds.isNotEmpty()) {
            kotlinx.coroutines.delay(6_000)
            backgroundIndex = (backgroundIndex + 1) % backgrounds.size
        }
    }
    LaunchedEffect(category.name, selectedSubcategory, channels) { awaitFrame(); awaitFrame(); runCatching { if (channels.isNotEmpty()) firstChannelRequester.requestFocus() } }

    Box(Modifier.fillMaxSize()) {
        if (backgrounds.isNotEmpty()) {
            Crossfade(targetState = backgrounds[backgroundIndex], animationSpec = tween(900), label = "category-background") { backgroundRes ->
                Image(
                    painter = painterResource(id = backgroundRes),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(NavyTop.copy(alpha = .88f), NavyBottom.copy(alpha = .96f)))))
        Column(
            Modifier
                .fillMaxSize()
                .padding(start = 20.dp, top = 8.dp, bottom = 10.dp)
        ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionTitle(category.name.uppercase())
            Spacer(Modifier.width(12.dp))
            Text("Escolha uma área", color = Muted, fontSize = 13.sp)
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                categoryDefinitions.forEachIndexed { index, _ ->
                    Box(
                        Modifier.width(if (index == selectedCategoryIndex) 16.dp else 5.dp).height(5.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (index == selectedCategoryIndex) FocusGold else White.copy(alpha = .45f))
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        LazyRow(
            Modifier.fillMaxWidth().focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(end = 20.dp)
        ) {
            itemsIndexed(categoryDefinitions, key = { _, item -> item.name }) { index, item ->
                CategoryCard(
                    category = item,
                    selected = index == selectedCategoryIndex,
                    onSelect = { selectedCategoryIndex = index; selectedSubcategory = item.subcategories.first() },
                    menuRequester = menuRequester
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionTitle("SUB-CATEGORIAS")
            Spacer(Modifier.width(10.dp))
            Text(category.name, color = FocusGold, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        LazyRow(
            Modifier.fillMaxWidth().focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(end = 20.dp)
        ) {
            items(category.subcategories, key = { it }) { sub ->
                SubcategoryChip(displaySubcategory(sub), sub == selectedSubcategory) { selectedSubcategory = sub }
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionTitle("CANAIS")
            Spacer(Modifier.width(10.dp))
            Text("${category.name} • ${displaySubcategory(selectedSubcategory)}", color = Muted, fontSize = 13.sp, maxLines = 1)
            Spacer(Modifier.weight(1f))
            Text("${channels.size} disponíveis", color = Muted, fontSize = 13.sp)
        }
        Spacer(Modifier.height(10.dp))
        if (channels.isEmpty()) {
            Box(
                Modifier.fillMaxWidth().height(70.dp).padding(end = 20.dp)
                    .clip(RoundedCornerShape(12.dp)).background(CardColor),
                contentAlignment = Alignment.CenterStart
            ) {
                Text("Nenhum canal com fonte disponível nesta subcategoria.", color = Muted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 16.dp), maxLines = 2)
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 170.dp),
                modifier = Modifier.fillMaxWidth().weight(1f).focusGroup(),
                contentPadding = PaddingValues(top = 2.dp, bottom = 20.dp, end = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(channels, key = { it.id }) { channel ->
                    ChannelGridCard(channel, context, firstChannelRequester, channel.id == channels.firstOrNull()?.id)
                }
            }
        }
        }
    }
}

@Composable private fun SectionTitle(text: String) { Text(text, color = White, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 7.dp)) }

@Composable
private fun CategoryCard(category: CategoryDefinition, selected: Boolean, onSelect: () -> Unit, menuRequester: FocusRequester) {
    var focused by remember { mutableStateOf(false) }
    val highlighted = selected || focused
    val backgrounds = remember(category.name) { categoryBackgrounds(category) }
    var backgroundIndex by remember(category.name) { mutableIntStateOf(0) }

    LaunchedEffect(category.name, backgrounds) {
        while (backgrounds.size > 1) {
            kotlinx.coroutines.delay(4_000)
            backgroundIndex = (backgroundIndex + 1) % backgrounds.size
        }
    }

    Box(
        Modifier
            .width(280.dp)
            .height(96.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(CardColor)
            .border(
                width = if (focused) 3.dp else 1.dp,
                color = if (focused) White else if (selected) GoldStart else CardBorder,
                shape = RoundedCornerShape(10.dp)
            )
            .onFocusChanged { focused = it.isFocused }
            .tvAction(onSelect)
            .focusProperties { left = menuRequester }
    ) {
        if (backgrounds.isNotEmpty()) {
            Crossfade(targetState = backgrounds[backgroundIndex], animationSpec = tween(900), label = "category-card-carousel") { res ->
                Image(
                    painter = painterResource(id = res),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        if (highlighted) listOf(GoldStart.copy(alpha = .9f), GoldEnd.copy(alpha = .7f))
                        else listOf(Color.Black.copy(alpha = .8f), Color.Black.copy(alpha = .35f))
                    )
                )
        )

        Row(
            Modifier.fillMaxSize().padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(id = category.logoRes),
                contentDescription = null,
                modifier = Modifier.size(width = 64.dp, height = 40.dp)
            )
            Spacer(Modifier.width(12.dp))
            Text(
                category.name,
                color = if (highlighted) Ink else White,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}
@Composable
private fun SubcategoryChip(name: String, selected: Boolean, onSelect: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Row(
        Modifier
            .height(42.dp)
            .clip(RoundedCornerShape(21.dp))
            .background(if (selected) Brush.horizontalGradient(listOf(GoldStart, GoldEnd)) else Brush.linearGradient(listOf(CardColor, CardColor)))
            .border(if (focused) 3.dp else 1.dp, if (focused) White else CardBorder, RoundedCornerShape(21.dp))
            .onFocusChanged { focused = it.isFocused }
            .tvAction(onSelect)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(name, color = if (selected) Ink else White, fontSize = 14.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
    }
}

@Composable
private fun FeaturedChannelCard(channel: Channel, context: Context, menuRequester: FocusRequester) {
    ChannelTile(
        channel = channel,
        context = context,
        modifier = Modifier.width(240.dp),
        focusLeftTo = menuRequester
    )
}
@Composable
private fun ChannelGridCard(
    channel: Channel,
    context: Context,
    firstRequester: FocusRequester? = null,
    isFirst: Boolean = false
) {
    ChannelTile(
        channel = channel,
        context = context,
        modifier = Modifier.fillMaxWidth(),
        firstRequester = firstRequester,
        isFirst = isFirst
    )
}
@Composable
private fun ChannelLogo(
    channel: Channel,
    modifier: Modifier = Modifier,
    scale: ContentScale = ContentScale.Crop
) {
    val local = localLogoResource(channel.id)
    Box(modifier, contentAlignment = Alignment.Center) {
        when {
            local != null -> Image(
                painter = painterResource(id = local),
                contentDescription = channel.name,
                modifier = Modifier.fillMaxSize(),
                contentScale = scale
            )
            !channel.logoUrl.isNullOrBlank() -> AsyncImage(
                model = channel.logoUrl,
                contentDescription = channel.name,
                modifier = Modifier.fillMaxSize(),
                contentScale = scale
            )
            else -> Text(
                channel.name,
                color = Ink,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                modifier = Modifier.padding(6.dp)
            )
        }
    }
}
@Composable
private fun SearchDialog(context: Context, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    val allChannels = remember { ChannelRepository.channels.filter(::hasPlayableSource) }
    val results = remember(query, allChannels) {
        if (query.isBlank()) allChannels else allChannels.filter { it.name.contains(query.trim(), true) || it.category.contains(query.trim(), true) || it.subcategory.contains(query.trim(), true) }
    }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Pesquisar canais", fontWeight = FontWeight.Bold) }, text = {
        Column(Modifier.fillMaxWidth().heightIn(max = 520.dp)) {
            OutlinedTextField(value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Nome do canal") }, leadingIcon = { Icon(Icons.Default.Search, null) })
            Spacer(Modifier.height(10.dp)); Text("${results.size} resultados", color = Muted, fontSize = 11.sp); Spacer(Modifier.height(6.dp))
            LazyVerticalGrid(columns = GridCells.Adaptive(minSize = 180.dp), modifier = Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { items(results, key = { it.id }) { channel -> SearchResultCard(channel) { openChannel(context, channel); onDismiss() } } }
        }
    }, confirmButton = { TextButton(onClick = onDismiss) { Text("Fechar") } })
}

@Composable private fun SearchResultCard(channel: Channel, onOpen: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().height(62.dp).clip(RoundedCornerShape(10.dp)).background(Surface).border(if (focused) 2.dp else 1.dp, if (focused) FocusGold else CardBorder, RoundedCornerShape(10.dp)).onFocusChanged { focused = it.isFocused }.tvAction(onOpen), verticalAlignment = Alignment.CenterVertically) {
        ChannelLogo(channel, Modifier.width(60.dp).fillMaxHeight().padding(5.dp)); Text(channel.name, color = White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 2, modifier = Modifier.padding(horizontal = 7.dp))
    }
}

@Composable
private fun FavoritesContent(context: Context) {
    val version = FavoritesStore.version
    val ids = remember(version) { favoriteIds(context) }
    val channels = remember(version) { ChannelRepository.channels.filter { it.id in ids && hasPlayableSource(it) } }
    Column(Modifier.fillMaxSize().padding(start = 20.dp, top = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { SectionTitle("FAVORITOS"); Spacer(Modifier.width(10.dp)); Text("${channels.size} canais", color = Muted, fontSize = 12.sp) }
        if (channels.isEmpty()) {
            Text("Ainda não adicionou canais aos favoritos.", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 12.dp))
        } else {
            LazyVerticalGrid(columns = GridCells.Adaptive(minSize = 170.dp), modifier = Modifier.fillMaxSize().focusGroup(), contentPadding = PaddingValues(top = 2.dp, bottom = 20.dp, end = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { items(channels, key = { it.id }) { channel -> ChannelGridCard(channel, context) } }
        }
    }
}

@Composable
private fun SettingsContent() {
    var autoplay by remember { mutableStateOf(true) }
    var showLiveBadge by remember { mutableStateOf(true) }
    Column(Modifier.fillMaxSize().padding(start = 20.dp, top = 8.dp, end = 20.dp)) {
        SectionTitle("CONFIGURAÇÕES")
        SettingsRow("Reprodução automática", "Iniciar o canal imediatamente ao selecionar.", autoplay) { autoplay = it }
        SettingsRow("Indicador AO VIVO", "Mostrar o estado LIVE nos cartões dos canais.", showLiveBadge) { showLiveBadge = it }
    }
}

@Composable
private fun SettingsRow(title: String, description: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp).clip(RoundedCornerShape(12.dp)).background(Surface).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(title, color = White, fontSize = 13.sp, fontWeight = FontWeight.Bold); Text(description, color = Muted, fontSize = 10.sp, modifier = Modifier.padding(top = 3.dp)) }
        Switch(checked = checked, onCheckedChange = onChecked)
    }
}

private object FavoritesStore {
    var version by mutableIntStateOf(0)
    fun toggle(context: Context, channelId: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val current = prefs.getStringSet(FAVORITES_KEY, emptySet())?.toMutableSet() ?: mutableSetOf()
        if (!current.add(channelId)) current.remove(channelId)
        prefs.edit().putStringSet(FAVORITES_KEY, current).apply()
        version++
    }
}

@Composable
private fun rememberFavoriteState(channelId: String): Boolean {
    val context = LocalContext.current
    val version = FavoritesStore.version
    return remember(version, channelId) { isFavorite(context, channelId) }
}

private fun favoriteIds(context: Context): Set<String> = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getStringSet(FAVORITES_KEY, emptySet())?.toSet() ?: emptySet()
private fun isFavorite(context: Context, channelId: String): Boolean = channelId in favoriteIds(context)

private fun channelInitials(name: String): String = name.split(Regex("\\s+")).filter { it.isNotBlank() }.take(3).joinToString("") { it.first().uppercase() }.take(4)

private fun displaySubcategory(value: String): String = when (value) {
    "News" -> "Notícias"; "Weather" -> "Meteorologia"; "Business" -> "Negócios"; "Legislative" -> "Legislativo"; "Public" -> "Serviço Público"; "General" -> "Geral"; "Sports" -> "Desporto"; "Auto" -> "Automobilismo"; "Outdoor" -> "Ar Livre"; "Religious" -> "Religioso"; "Movies" -> "Filmes"; "Series" -> "Séries"; "Classic" -> "Clássicos"; "Kids" -> "Infantil"; "Animation" -> "Animação"; "Music" -> "Música"; "Entertainment" -> "Entretenimento"; "Comedy" -> "Comédia"; "Interactive" -> "Interativo"; "Relax" -> "Relaxamento"; "Family" -> "Família"; "Culture" -> "Cultura"; "Documentary" -> "Documentários"; "Education" -> "Educação"; "Science" -> "Ciência"; "Lifestyle" -> "Estilo de vida"; "Cooking" -> "Culinária"; "Travel" -> "Viagens"; "Shop" -> "Compras"; else -> value
}

private fun channelsFor(category: String, subcategory: String): List<Channel> = ChannelRepository.channels.filter { it.category == category && it.subcategory == subcategory && hasPlayableSource(it) }
private fun hasPlayableSource(channel: Channel): Boolean = channel.streamUrl?.let(PlaylistResolver::isDirectMediaUrl) == true || channel.playlistUrls.isNotEmpty()

private fun openChannel(context: Context, channel: Channel) {
    val intent = Intent(context, PlayerActivity::class.java).apply {
        addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        putExtra("channelId", channel.id)
        putExtra("channelName", channel.name)
        channel.streamUrl?.trim()?.takeIf { it.isNotEmpty() }?.let { putExtra("streamUrl", it) }
    }
    context.startActivity(intent)
}

