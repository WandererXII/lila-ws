package lila.ws

import akka.actor.typed.ActorRef

import lila.ws.ipc.ClientMsg

object Bus {

  type Chan = String

  private val impl = new util.EventBus[ClientMsg, Chan, ActorRef[ClientMsg]](
    initialCapacity = 8192,
    publish = (actor, event) => actor ! event,
  )

  def subscribe   = impl.subscribe _
  def unsubscribe = impl.unsubscribe _

  def publish(chan: ChanSelect, event: ClientMsg): Unit =
    impl.publish(chan(channel), event)

  type ChanSelect = Bus.channel.type => Chan

  object channel {
    def sri(s: Sri)               = s"sri/${s.value}"
    def flag(f: Flag)             = s"flag/${f.value}"
    val mlat                      = "mlat"
    val all                       = "all"
    val lobby                     = "lobby"
    val api                       = "api"
    def userTv(userId: User.ID)   = s"userTv/$userId"
    def room(id: RoomId)          = s"room/${id.value}"
    def tourStanding(id: Tour.ID) = s"tour-standing/$id"
    def externalChat(id: RoomId)  = s"external-chat/${id.value}"
  }

  def size                     = impl.size
  def sizeOf(chan: ChanSelect) = impl sizeOf chan(channel)

  // distinct bus for internal events
  val internal = new util.EventBus[Any, Chan, PartialFunction[Any, Unit]](
    initialCapacity = 16,
    publish = (listener, event) => listener.lift(event).unit,
  )
}
