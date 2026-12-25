package app.mashhad
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import coil.compose.AsyncImage
import kotlinx.coroutines.*

class MainActivity : ComponentActivity() {
  override fun onCreate(b: Bundle?) {
    super.onCreate(b)
    setContent {
      MaterialTheme(darkColorScheme(primary = Color(0xFF19C3B1), background = Color(0xFF0E1116), surface = Color(0xFF0E1116))) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { Surface(Modifier.fillMaxSize()) { App() } }
      }
    }
  }
}

@Composable fun App() {
  val ctx = LocalContext.current
  val scope = rememberCoroutineScope()
  var server by remember { mutableStateOf<Server?>(null) }
  var cat by remember { mutableStateOf<Catalog?>(null) }
  var setup by remember { mutableStateOf(false) }
  var status by remember { mutableStateOf("جاري التحميل…") }
  var error by remember { mutableStateOf("") }
  var busy by remember { mutableStateOf(false) }
  fun load(force: Boolean = false, input: Server? = null) = scope.launch {
    busy = true; error = ""
    try {
      withContext(Dispatchers.IO) {
        val s = if (input != null) Repo.save(ctx, input) else Repo.server(ctx, force)
        if (s == null) setup = true else {
          setup = false; server = s
          cat = Repo.catalog(ctx, s, force) { status = "تحميل المكتبة $it من 4…" }
        }
      }
    } catch (e: Exception) { error = "صار خطأ، تأكد من الإنترنت والبيانات" }
    busy = false
  }
  LaunchedEffect(Unit) { load() }
  val c = cat
  when {
    c != null -> Home(c, server!!, busy, error) { load(true) }
    setup -> Setup(busy, error) { load(input = it) }
    else -> Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
      if (error.isEmpty()) { CircularProgressIndicator(); Text(status, Modifier.padding(16.dp)) }
      else { Text(error); Button({ load() }) { Text("إعادة المحاولة") } }
    }
  }
}

@Composable fun Setup(busy: Boolean, error: String, done: (Server) -> Unit) {
  var h by remember { mutableStateOf("") }
  var u by remember { mutableStateOf("") }
  var p by remember { mutableStateOf("") }
  Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp), Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
    Text("إعداد سيرفر Xtream", style = MaterialTheme.typography.headlineSmall)
    OutlinedTextField(h, { h = it }, Modifier.fillMaxWidth(), label = { Text("http://host:port") }, singleLine = true)
    OutlinedTextField(u, { u = it }, Modifier.fillMaxWidth(), label = { Text("اسم المستخدم") }, singleLine = true)
    OutlinedTextField(p, { p = it }, Modifier.fillMaxWidth(), label = { Text("كلمة المرور") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
    Text(error, color = MaterialTheme.colorScheme.error)
    Button({ done(Server(h.trim().trimEnd('/'), u.trim(), p.trim())) }, Modifier.fillMaxWidth(), enabled = !busy) { Text(if (busy) "انتظر…" else "حفظ للجميع") }
  }
}

fun play(ctx: android.content.Context, w: Watch) = ctx.startActivity(Intent(ctx, PlayerActivity::class.java)
  .putExtra("url", w.url).putExtra("name", w.name).putExtra("id", w.id).putExtra("tmdb", w.tmdb)
  .putExtra("season", w.season).putExtra("episode", w.episode))

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun Home(c: Catalog, s: Server, busy: Boolean, error: String, refresh: () -> Unit) {
  val ctx = LocalContext.current
  var tab by remember { mutableStateOf(0) }
  var q by remember { mutableStateOf("") }
  var picked by remember { mutableStateOf<Item?>(null) }
  val movies = remember(c) { c.items.filter { !it.series } }
  val series = remember(c) { c.items.filter { it.series } }
  val rows = remember(c) { c.items.groupBy { it.cat }.toList() }
  val open = { i: Item -> if (i.series) { picked = i } else play(ctx, Watch(s.url("movie", i.id, i.ext), i.name, i.id)); Unit }
  Scaffold(
    topBar = { TopAppBar({ Text("مشهد", color = MaterialTheme.colorScheme.primary) }, actions = {
      TextButton(refresh, enabled = !busy) { Text(if (busy) "جاري التحديث…" else if (error.isEmpty()) "تحديث" else "فشل، أعد") } }) },
    bottomBar = { NavigationBar {
      listOf("⌂" to "الرئيسية", "▶" to "أفلام", "☰" to "مسلسلات", "⌕" to "بحث").forEachIndexed { i, t ->
        NavigationBarItem(tab == i, { tab = i }, { Text(t.first, fontSize = 22.sp) }, label = { Text(t.second) }) }
    } }
  ) { pad ->
    Column(Modifier.padding(pad)) {
      if (tab == 0) LazyColumn {
        item { movies.firstOrNull()?.let { m ->
          Box(Modifier.fillMaxWidth().height(220.dp).clickable { open(m) }) {
            AsyncImage(m.image, m.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Text("▶  ${m.name}", Modifier.align(Alignment.BottomStart).background(Color(0xAA000000)).padding(12.dp))
          } } }
        items(rows) { (id, list) ->
          Text(c.cats[id] ?: "منوعات", Modifier.padding(12.dp), style = MaterialTheme.typography.titleMedium)
          LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(list) { Poster(it, Modifier.width(115.dp), open) } }
        }
      } else {
        if (tab == 3) OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().padding(12.dp), label = { Text("ابحث") }, singleLine = true)
        val list = when (tab) { 1 -> movies; 2 -> series; else -> remember(q, c) { c.items.filter { q.isNotBlank() && it.name.contains(q, true) } } }
        key(tab) { LazyVerticalGrid(GridCells.Adaptive(105.dp), contentPadding = PaddingValues(12.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          items(list) { Poster(it, Modifier.fillMaxWidth(), open) } } }
      }
    }
  }
  picked?.let { item ->
    val eps by produceState<List<Pair<String, Watch>>?>(null, item) {
      value = withContext(Dispatchers.IO) { runCatching { Repo.episodes(s, item.id) }.getOrDefault(emptyList()) } }
    ModalBottomSheet({ picked = null }) {
      Text(item.name, Modifier.padding(16.dp), style = MaterialTheme.typography.titleLarge)
      val l = eps
      if (l == null) CircularProgressIndicator(Modifier.padding(16.dp))
      else if (l.isEmpty()) Text("ماكو حلقات", Modifier.padding(16.dp))
      else LazyColumn { items(l) { e -> Text(e.first, Modifier.fillMaxWidth().clickable { play(ctx, e.second) }.padding(16.dp)) } }
    }
  }
}

@Composable fun Poster(i: Item, m: Modifier, open: (Item) -> Unit) = Column(m.clickable { open(i) }) {
  AsyncImage(i.image, i.name, Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(10.dp)).background(Color(0xFF1C222B)), contentScale = ContentScale.Crop)
  Text(i.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp)
}