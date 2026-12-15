package lila.ws
package ipc

trait ClientMsg

sealed trait ClientCtrl extends ClientMsg

object ClientCtrl {
  case object Disconnect            extends ClientCtrl
  case object RoomStop              extends ClientCtrl
  case object ApiDisconnect         extends ClientCtrl
  // leave that room only; sent to all sockets of a user
  case class RoomKick(roomId: RoomId) extends ClientCtrl
  case class Broom(oldSeconds: Int) extends ClientCtrl
}

case class SetTroll(v: IsTroll) extends ClientMsg
