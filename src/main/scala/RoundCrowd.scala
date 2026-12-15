package lila.ws

import java.util.concurrent.ConcurrentHashMap
import scala.concurrent.ExecutionContext
import scala.concurrent.duration._

import shogi.Color

import lila.ws.ipc._

final class RoundCrowd(
    lila: Lila,
    json: CrowdJson,
    groupedWithin: util.GroupedWithin,
)(implicit ec: ExecutionContext) {

  import RoundCrowd._

  private val rounds = new ConcurrentHashMap[RoomId, RoundState](4096)

  def connect(roomId: RoomId, user: Option[User], player: Option[Color]): Unit =
    rounds
      .compute(
        roomId,
        (_, cur) => {
          val round = Option(cur).getOrElse(RoundState()).connect(user, player)
          publish(roomId, round)
          round
        },
      )
      .unit

  def disconnect(roomId: RoomId, user: Option[User], player: Option[Color]): Unit = {
    rounds
      .computeIfPresent(
        roomId,
        (_, round) => {
          val newRound = round.disconnect(user, player)
          publish(roomId, newRound)
          if (newRound.isEmpty) null else newRound
        },
      )
      .unit
  }

  def botOnline(roomId: RoomId, color: Color, online: Boolean): Unit =
    rounds
      .compute(
        roomId,
        (_, cur) => {
          Option(cur).getOrElse(RoundState()).botOnline(color, online) match {
            case None        => cur
            case Some(round) =>
              publish(roomId, round)
              if (round.isEmpty) null else round
          }
        },
      )
      .unit

  // lila can't send r/bot/online false for streams that were open when it stopped
  def resetBots(): Unit =
    rounds.keySet.forEach { roomId =>
      rounds
        .computeIfPresent(
          roomId,
          (_, round) =>
            if (round.bots.forall(0 == _)) round
            else {
              val newRound = round.copy(bots = Color.Map(0, 0))
              publish(roomId, newRound)
              if (newRound.isEmpty) null else newRound
            },
        )
        .unit
    }

  def getUsers(roomId: RoomId): Set[User.ID] =
    Option(rounds get roomId).fold(Set.empty[User.ID])(_.room.users.keySet)

  def isPresent(roomId: RoomId, userId: User.ID): Boolean =
    Option(rounds get roomId).exists(_.room.users contains userId)

  def emitAllOnline(): Unit = {
    val outputs = Vector.newBuilder[Output]
    rounds.forEach { (roomId, round) =>
      if (!round.isEmpty) outputs += outputOf(roomId, round)
    }
    outputs.result().grouped(emitAllBatchSize) foreach { batch =>
      lila.emit.round(LilaIn.RoundOnlines(batch))
    }
  }

  private def publish(roomId: RoomId, round: RoundState): Unit =
    outputBatch(outputOf(roomId, round))

  private val outputBatch = groupedWithin[Output](512, 700.millis) { outputs =>
    val aggregated = outputs
      .foldLeft(Map.empty[RoomId, Output]) { case (crowds, crowd) =>
        crowds.updated(crowd.room.roomId, crowd)
      }
      .values
    lila.emit.round(LilaIn.RoundOnlines(aggregated))
    aggregated foreach { output =>
      json round output foreach {
        Bus.publish(_ room output.room.roomId, _)
      }
    }
  }

  def size = rounds.size
}

object RoundCrowd {

  private val emitAllBatchSize = 1024

  case class Output(room: RoomCrowd.Output, players: Color.Map[Int]) {
    def isEmpty = room.members == 0 && players.sente == 0 && players.gote == 0
  }

  def outputOf(roomId: RoomId, round: RoundState) =
    Output(
      room = RoomCrowd.outputOf(roomId, round.room),
      players =
        Color.Map(round.players.sente + round.bots.sente, round.players.gote + round.bots.gote),
    )

  case class RoundState(
      room: RoomCrowd.RoomState = RoomCrowd.RoomState(),
      players: Color.Map[Int] = Color.Map(0, 0),
      // bot API streams, counted apart so a lila restart can clear them
      bots: Color.Map[Int] = Color.Map(0, 0),
  ) {
    def connect(user: Option[User], player: Option[Color]) =
      copy(
        room = if (player.isDefined) room else room connect user,
        players = player.fold(players)(c => players.update(c, _ + 1)),
      )
    def disconnect(user: Option[User], player: Option[Color]) =
      copy(
        room = if (player.isDefined) room else room disconnect user,
        players = player.fold(players)(c => players.update(c, nb => Math.max(0, nb - 1))),
      )
    def botOnline(color: Color, online: Boolean): Option[RoundState] = Some {
      copy(bots = bots.update(color, nb => if (online) nb + 1 else Math.max(0, nb - 1)))
    }
    def isEmpty = room.isEmpty && players.forall(1 > _) && bots.forall(1 > _)
  }
}
