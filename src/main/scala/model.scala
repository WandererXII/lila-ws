package lila.ws

import shogi.Color

trait StringValue extends Any {
  def value: String
  override def toString = value
}
trait IntValue extends Any {
  def value: Int
  override def toString = value.toString
}

case class User(id: User.ID) extends AnyVal

object User {
  type ID = String
}

object Game {
  case class Id(value: String) extends AnyVal with StringValue {
    def full(playerId: PlayerId) = FullId(s"$value${playerId.value}")
  }
  case class FullId(value: String) extends AnyVal with StringValue {
    def gameId   = Id(value take 8)
    def playerId = PlayerId(value drop 8)
  }
  case class PlayerId(value: String) extends AnyVal with StringValue

  case class Player(id: PlayerId, userId: Option[User.ID])

  // must only contain invariant data (no status, turns, or termination)
  // because it's cached in Mongo.scala
  case class Round(id: Id, players: Color.Map[Player], ext: Option[RoundExt]) {
    def player(id: PlayerId, userId: Option[User.ID]): Option[RoundPlayer] =
      Color.all.collectFirst {
        case c if players(c).id == id && players(c).userId == userId => RoundPlayer(id, c, ext)
      }
  }

  case class RoundPlayer(
      id: PlayerId,
      color: Color,
      ext: Option[RoundExt],
  ) {
    def tourId  = ext collect { case RoundExt.Tour(id) => id }
    def simulId = ext collect { case RoundExt.Simul(id) => id }
  }

  sealed abstract trait RoundExt { val id: String }
  object RoundExt                {
    case class Tour(id: String)  extends RoundExt
    case class Simul(id: String) extends RoundExt
  }
}

object Simul {
  type ID = String
}

object Tour {
  type ID = String
}

object Study {
  type ID = String
}

object Team {
  type ID = String

  // lila: lila.team.Team.ChatFor
  object ChatFor {
    val LEADERS = 10
    val MEMBERS = 20
  }
}

object Chatroom {
  val lishogiChatroomId = "lishogi-chatroom"
}

object Challenge {
  case class Id(value: String) extends AnyVal with StringValue
  sealed trait Challenger
  case class Anon(secret: String) extends Challenger
  case class User(userId: String) extends Challenger
  case object Open                extends Challenger
}

case class Sri(value: String) extends AnyVal with StringValue

object Sri {
  def random                         = Sri(util.Util.random string 12)
  private val validRegex             = """^[\w-]{1,64}$""".r
  def from(str: String): Option[Sri] =
    if (validRegex.matches(str)) Some(Sri(str))
    else None
}

case class Flag private (value: String) extends AnyVal with StringValue

object Flag {
  def make(value: String) =
    value match {
      case "simul" | "tournament" => Some(Flag(value))
      case _                      => None
    }
}

case class IpAddress(value: String) extends AnyVal with StringValue

case class Path(value: String) extends AnyVal with StringValue

case class ChapterId(value: String) extends AnyVal with StringValue

case class JsonString(value: String) extends AnyVal with StringValue

case class SocketVersion(value: Int) extends AnyVal with IntValue with Ordered[SocketVersion] {
  def compare(other: SocketVersion) = Integer.compare(value, other.value)
}

case class IsTroll(value: Boolean) extends AnyVal

case class RoomId(value: String) extends AnyVal with StringValue

object RoomId {
  def apply(v: StringValue): RoomId = RoomId(v.value)
}

case class RoundEventFlags(
    watcher: Boolean,
    owner: Boolean,
    player: Option[shogi.Color],
    troll: Boolean,
)

case class UserTv(value: User.ID) extends AnyVal with StringValue

// both values are in centiseconds
case class LagMetrics(
    clientLagCentis: Option[Int],
    clientStepTimeCentis: Option[Int],
)
