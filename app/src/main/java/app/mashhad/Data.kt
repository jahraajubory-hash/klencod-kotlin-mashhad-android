package app.mashhad
import android.content.Context
import android.net.Uri
import org.json.*
import java.io.File
import java.net.*

// ضع بيانات مشروعك من Supabase هنا
const val SB_URL = "https://tnnwwbkhqgtqdiwqldzj.supabase.co"
const val SB_KEY = "sb_publishable_qni9YiwoUi8YjKI7marLLg_JvygtBmg"

data class Server(val host: String, val user: String, val pass: String) {
  fun api(a: String) = "$host/player_api.php?username=${Uri.encode(user)}&password=${Uri.encode(pass)}&action=$a"
  fun url(kind: String, id: String, ext: String) = "$host/$kind/${Uri.encode(user)}/${Uri.encode(pass)}/$id.$ext"
}
data class Watch(val url: String, val name: String, val id: String, val tmdb: String = "", val season: String = "", val episode: String = "")
data class Item(val id: String, val name: String, val image: String, val cat: String, val ext: String, val series: Boolean)
data class Catalog(val items: List<Item>, val cats: Map<String, String>)

fun <T> JSONArray.list(f: (JSONObject) -> T) = (0 until length()).map { f(getJSONObject(it)) }

object Repo {
  private fun open(u: String) = (URL(u).openConnection() as HttpURLConnection).apply {
    connectTimeout = 20000; readTimeout = 90000; setRequestProperty("User-Agent", "Mashhad/1.0")
  }
  fun get(u: String) = open(u).inputStream.bufferedReader().use { it.readText() }
  private fun sb(body: String? = null): String {
    val c = open("$SB_URL/rest/v1/config?select=*")
    c.setRequestProperty("apikey", SB_KEY)
    if (body != null) {
      c.doOutput = true; c.setRequestProperty("Content-Type", "application/json")
      c.outputStream.use { it.write(body.toByteArray()) }
      if (c.responseCode == 409) return "" // سبق وانحفظ
    }
    return c.inputStream.bufferedReader().use { it.readText() }
  }
  private fun prefs(c: Context) = c.getSharedPreferences("server", 0)
  fun server(c: Context, refresh: Boolean = false): Server? {
    val p = prefs(c)
    if (!refresh) p.getString("h", null)?.let { return Server(it, p.getString("u", "")!!, p.getString("p", "")!!) }
    val a = JSONArray(sb())
    if (a.length() == 0) return null
    val o = a.getJSONObject(0)
    val s = Server(o.getString("host"), o.getString("username"), o.getString("password"))
    p.edit().putString("h", s.host).putString("u", s.user).putString("p", s.pass).apply()
    return s
  }
  fun save(c: Context, s: Server): Server {
    val info = JSONObject(get(s.api(""))).getJSONObject("user_info")
    check(info.optInt("auth") == 1) { "بيانات السيرفر غلط" }
    sb(JSONObject().put("host", s.host).put("username", s.user).put("password", s.pass).toString())
    return server(c, true)!!
  }
  private val files = listOf("get_vod_streams", "get_series", "get_vod_categories", "get_series_categories")
  fun catalog(c: Context, s: Server, force: Boolean, progress: (Int) -> Unit): Catalog {
    val data = files.mapIndexed { i, a ->
      val f = File(c.filesDir, "$a.json")
      if (force || !f.exists()) {
        progress(i + 1)
        val t = File(c.filesDir, "$a.tmp")
        open(s.api(a)).inputStream.use { inp -> t.outputStream().use { inp.copyTo(it) } }
        JSONArray(t.readText()) // تأكد الملف سليم
        check(t.renameTo(f))
      }
      JSONArray(f.readText())
    }
    val movies = data[0].list { Item(it.optString("stream_id"), it.optString("name"), it.optString("stream_icon"),
      "m" + it.optString("category_id"), it.optString("container_extension", "mp4"), false) }
    val series = data[1].list { Item(it.optString("series_id"), it.optString("name"), it.optString("cover"),
      "s" + it.optString("category_id"), "", true) }
    val cats = data[2].list { "m" + it.optString("category_id") to it.optString("category_name") } +
      data[3].list { "s" + it.optString("category_id") to it.optString("category_name") }
    return Catalog(movies + series, cats.toMap())
  }
  fun episodes(s: Server, id: String): List<Pair<String, Watch>> {
    val root = JSONObject(get(s.api("get_series_info") + "&series_id=$id"))
    val info = root.optJSONObject("info")
    val tmdb = info?.optString("tmdb_id")?.ifEmpty { info.optString("tmdb") } ?: ""
    val name = info?.optString("name") ?: ""
    val e = root.optJSONObject("episodes") ?: return emptyList()
    return e.keys().asSequence().sortedBy { it.toIntOrNull() ?: 0 }.flatMap { season ->
      e.getJSONArray(season).list {
        "م$season • ح${it.optString("episode_num")}  ${it.optString("title")}" to
          Watch(s.url("series", it.optString("id"), it.optString("container_extension", "mp4")), name, "", tmdb, season, it.optString("episode_num"))
      }
    }.toList()
  }
}
