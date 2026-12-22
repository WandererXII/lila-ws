package lila.ws

import scala.concurrent.ExecutionContext
import scala.concurrent.Future
import scala.concurrent.duration._

import com.github.blemale.scaffeine.Cache
import com.github.blemale.scaffeine.Scaffeine

object Palantir {

  private class Channel {

    private val members: Cache[User.ID, Unit] = Scaffeine()
      .expireAfterWrite(7.seconds)
      .maximumSize(256)
      .build[User.ID, Unit]()

    def add(userId: User.ID) = members.put(userId, ())

    def userIds = members.asMap().keys
  }

  private val channels: Cache[RoomId, Channel] = Scaffeine()
    .expireAfterWrite(1.minute)
    .maximumSize(1_024)
    .build[RoomId, Channel]()

  // Access is checked on each ping rather than on connection, as few connections ever use voice chat
  def onPing(room: RoomActor.State, user: Option[User], isAllowed: User => Future[Boolean])(
      emit: ClientEmit,
  )(implicit ec: ExecutionContext): Unit =
    if (!room.isTroll.value) user foreach { u =>
      isAllowed(u) foreach { allowed =>
        if (allowed) emit(respondToPing(room.id, u))
      }
    }

  private def respondToPing(roomId: RoomId, user: User): ipc.ClientIn.Palantir = {
    val channel = channels.get(roomId, _ => new Channel)
    channel.add(user.id)
    Monitor.palantirChannels.update(channels.estimatedSize().toDouble)
    ipc.ClientIn.Palantir(channel.userIds.filter(user.id.!=))
  }
}
