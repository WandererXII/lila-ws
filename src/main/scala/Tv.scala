package lila.ws

import java.util.concurrent.ConcurrentHashMap
import scala.concurrent.duration._
import scala.jdk.CollectionConverters._
import scala.util.Try

import com.github.blemale.scaffeine.Cache
import com.github.blemale.scaffeine.Scaffeine
import play.api.libs.json.Json

import lila.ws.ipc._

object Tv {

  private val cache: Cache[String, Boolean] = Scaffeine()
    .expireAfterWrite(2.hours)
    .maximumSize(2_048)
    .build[String, Boolean]()

  // channel -> current game id; doesn't expire, so a game current for over 2 hours is still told about the switch
  private val current = new ConcurrentHashMap[String, String]()

  def select(out: LilaOut.TvSelect): Unit = {
    val cliMsg = ClientIn.tvSelect(out.json)
    (cache.asMap().keySet ++ current.values.asScala) foreach { gameId =>
      Bus.publish(_ room RoomId(gameId), cliMsg)
    }
    channelOf(out.json) foreach { channel =>
      Option(current.put(channel, out.gameId.value)) foreach { cache.put(_, true) }
    }
    cache.put(out.gameId.value, true)
  }

  private def channelOf(json: JsonString): Option[String] =
    Try(Json.parse(json.value)).toOption.flatMap(js => (js \ "channel").asOpt[String])
}
