package lila.ws

import java.util.concurrent.ConcurrentHashMap
import scala.collection.mutable
import scala.concurrent.ExecutionContext
import scala.concurrent.duration._

import akka.actor.typed.Scheduler

import lila.ws.ipc._

final class Users(implicit scheduler: Scheduler, ec: ExecutionContext) {

  private val users = new ConcurrentHashMap[User.ID, Set[Client]](4096)

  private val disconnects = mutable.Set.empty[User.ID]

  private def publish(msg: Any) = Bus.internal.publish("users", msg)

  util.SafeSchedule.withFixedDelay(scheduler, "users.disconnects", 7.seconds, 5.seconds) {
    disconnects.synchronized {
      if (disconnects.nonEmpty) {
        val batch = disconnects.toSet
        disconnects.clear()
        publish(LilaIn.DisconnectUsers(batch))
      }
    }
  }

  def connect(user: User, client: Client, silently: Boolean = false): Unit =
    users
      .compute(
        user.id,
        {
          case (_, null) =>
            disconnects.synchronized {
              if (!disconnects.remove(user.id)) publish(LilaIn.ConnectUser(user, silently))
            }
            Set(client)
          case (_, clients) =>
            clients + client
        },
      )
      .unit

  def disconnect(user: User, client: Client): Unit =
    users
      .computeIfPresent(
        user.id,
        (_, clients) => {
          val newClients = clients - client
          if (newClients.isEmpty) {
            disconnects.synchronized { disconnects add user.id }
            null
          } else newClients
        },
      )
      .unit

  def tellOne(userId: User.ID, payload: ClientMsg): Unit =
    Option(users get userId) foreach {
      _ foreach { _ ! payload }
    }

  def tellMany(userIds: Iterable[User.ID], payload: ClientMsg): Unit =
    userIds foreach { tellOne(_, payload) }

  def kick(userId: User.ID): Unit =
    Option(users get userId) foreach {
      _ foreach { _ ! ClientCtrl.Disconnect }
    }

  def setTroll(userId: User.ID, v: IsTroll): Unit =
    Option(users get userId) foreach {
      _ foreach { _ ! ipc.SetTroll(v) }
    }

  def isOnline(userId: User.ID): Boolean = users containsKey userId

  def size = users.size
}
