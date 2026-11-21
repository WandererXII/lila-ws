package lila.ws
package ipc

import play.api.libs.json._

import shogi.Centis
import shogi.Color
import shogi.LagMetrics
import shogi.format.usi.Usi

sealed trait LilaIn {
  def write: String
  def critical: Boolean = false // will be buffered and resent after lila reboots
}

object LilaIn {

  sealed trait Site extends LilaIn

  sealed trait Lobby extends LilaIn

  sealed trait Room      extends LilaIn
  sealed trait Simul     extends Room
  sealed trait Team      extends Room
  sealed trait Chatroom  extends Room
  sealed trait Tour      extends Room
  sealed trait Study     extends Room
  sealed trait Round     extends Room
  sealed trait Challenge extends Room

  sealed trait AnyRoom
      extends Simul
      with Team
      with Chatroom
      with Tour
      with Study
      with Round
      with Challenge

  case class TellSri(sri: Sri, userId: Option[User.ID], payload: JsValue) extends Site with Lobby {
    def write = s"tell/sri ${sri.value} ${optional(userId)} ${Json.stringify(payload)}"
  }

  case class TellUser(userId: User.ID, payload: JsObject) extends Site {
    def write = s"tell/user $userId ${Json.stringify(payload)}"
  }

  case class NotifiedBatch(userIds: Iterable[User.ID]) extends Site {
    def write = s"notified/batch ${commas(userIds)}"
  }

  case class Lags(value: Map[User.ID, Int]) extends Site {
    def write = s"lags ${commas(value.map { case (user, lag) => s"$user:$lag" })}"
  }

  case class ConnectUser(user: User, silently: Boolean) extends Site {
    def write = s"connect/user ${user.id}"
  }

  case class DisconnectUsers(userIds: Set[User.ID]) extends Site {
    def write = s"disconnect/users ${commas(userIds)}"
  }

  case object WsBoot extends Site {
    def write             = "boot"
    override def critical = true
  }

  type SriUserId = (Sri, Option[User.ID])
  case class ConnectSris(sris: Iterable[SriUserId]) extends Lobby {
    private def render(su: SriUserId) = s"${su._1.value}${su._2.fold("")(" " + _)}"
    def write                         = s"connect/sris ${commas(sris map render)}"
  }

  case class DisconnectSris(sris: Iterable[Sri]) extends Lobby {
    def write = s"disconnect/sris ${commas(sris)}"
  }

  case class Counters(members: Int, rounds: Int) extends Lobby {
    def write = s"counters $members $rounds"
  }

  case class KeepAlives(roomIds: Iterable[RoomId]) extends AnyRoom {
    def write = s"room/alives ${commas(roomIds)}"
  }
  case class ChatSay(roomId: RoomId, userId: User.ID, msg: String) extends AnyRoom {
    def write = s"chat/say ${roomId.value} $userId $msg"
  }
  case class ChatTimeout(
      roomId: RoomId,
      userId: User.ID,
      suspectId: User.ID,
      reason: String,
      text: String,
  ) extends AnyRoom {
    def write = s"chat/timeout ${roomId.value} $userId $suspectId $reason $text"
  }

  case class TellRoomSri(roomId: RoomId, tellSri: TellSri) extends Study with Round with Tour {
    import tellSri._
    def write = s"tell/room/sri ${roomId.value} ${sri.value} ${optional(userId)} ${Json.stringify(payload)}"
  }

  case class RoomSetVersions(versions: Iterable[(String, SocketVersion)]) extends AnyRoom {
    def write =
      s"room/versions ${commas(versions.map { case (r, v) =>
          s"$r:${v.value}"
        })}"
    override def critical = true
  }

  case class WaitingUsers(
      roomId: RoomId,
      name: String,
      present: Set[User.ID],
      standby: Set[User.ID],
  ) extends Tour {
    def write = s"tour/waiting ${roomId.value} ${commas(present intersect standby)}"
  }

  case class RoundPlayerDo(fullId: Game.FullId, payload: JsValue) extends Round {
    def write = s"r/do ${fullId.value} ${Json.stringify(payload)}"
  }

  case class RoundMove(fullId: Game.FullId, usi: Usi, ply: Int, blur: Boolean, lag: LagMetrics)
      extends Round {
    private def centis(c: Option[Centis]) = optional(c.map(_.centis.toString))
    def write                             =
      s"r/move ${fullId.value} ${usi.usi} $ply ${boolean(blur)} ${centis(lag.clientLag)} ${centis(lag.clientStepTime)}"
    override def critical = true
  }

  case class RoundBerserk(gameId: Game.Id, userId: User.ID) extends Round {
    def write = s"r/berserk ${gameId.value} $userId"
  }

  case class RoundHold(fullId: Game.FullId, ip: IpAddress, mean: Int, sd: Int) extends Round {
    def write = s"r/hold ${fullId.value} ${ip.value} $mean $sd"
  }
  case class RoundSelfReport(
      fullId: Game.FullId,
      ip: IpAddress,
      userId: Option[User.ID],
      name: String,
  ) extends Round {
    def write = s"r/report ${fullId.value} ${ip.value} ${optional(userId)} $name"
  }

  case class RoundFlag(gameId: Game.Id, color: Color, playerId: Option[Game.PlayerId])
      extends Round {
    def write = s"r/flag ${gameId.value} ${writeColor(color)} ${optional(playerId.map(_.value))}"
  }

  case class RoundBye(fullId: Game.FullId) extends Round {
    def write = s"r/bye ${fullId.value}"
  }

  case class PlayerChatSay(roomId: RoomId, userIdOrColor: Either[User.ID, Color], msg: String)
      extends Round {
    def author = userIdOrColor.fold(identity, writeColor)
    def write  = s"chat/say ${roomId.value} $author $msg"
  }
  case class WatcherChatSay(roomId: RoomId, userId: User.ID, msg: String) extends Round {
    def write = s"chat/say/w ${roomId.value} $userId $msg"
  }

  case class RoundOnlines(many: Iterable[RoundCrowd.Output]) extends Round {
    private def one(r: RoundCrowd.Output) =
      if (r.isEmpty) r.room.roomId.value
      else s"${r.room.roomId.value}${boolean(r.players.sente > 0)}${boolean(r.players.gote > 0)}"
    def write = s"r/ons ${commas(many map one)}"
  }

  case class ChallengePings(ids: Iterable[RoomId]) extends Challenge {
    def write = s"challenge/pings ${commas(ids)}"
  }

  case class ReqResponse(reqId: Int, value: String) extends Study with Site {
    def write = s"req/response $reqId $value"
  }

  private def commas(as: Iterable[Any]): String   = if (as.isEmpty) "-" else as mkString ","
  private def boolean(b: Boolean): String         = if (b) "+" else "-"
  private def optional(s: Option[String]): String = s getOrElse "-"
  private def writeColor(c: Color): String        = c.fold("b", "w")
}
