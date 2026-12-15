package lila.ws

import akka.actor.typed.Behavior
import akka.actor.typed.scaladsl.ActorContext
import akka.actor.typed.scaladsl.Behaviors

import lila.ws.ipc._
import lila.ws.util.Util.nowSeconds

object ClientActor {

  val maxWatchedGames = 256

  case class State(
      watchedGames: Vector[Game.Id] = Vector.empty, // oldest first
      lastPing: Int = nowSeconds,
      tourReminded: Boolean = false,
  )

  // drops the oldest ones past the limit
  def addWatchedGames(
      watched: Vector[Game.Id],
      gameIds: Set[Game.Id],
  ): (Vector[Game.Id], Vector[Game.Id]) = {
    val all = watched.filterNot(gameIds.contains) ++ gameIds
    all.splitAt(all.size - maxWatchedGames) match {
      case (evicted, kept) => (kept, evicted)
    }
  }

  def onStart(deps: Deps, ctx: ActorContext[ClientMsg]): Unit = {
    LilaWsServer.connections.incrementAndGet
    busChansOf(deps.req) foreach { Bus.subscribe(_, ctx.self) }
  }

  def onStop(state: State, deps: Deps, ctx: ActorContext[ClientMsg]): Unit = {
    import deps._
    try {
      clientIn(ClientIn.Disconnect)
      LilaWsServer.connections.decrementAndGet
      if (state.watchedGames.nonEmpty) Sfens.unwatch(state.watchedGames, ctx.self)
      (Bus.channel.mlat :: busChansOf(req)) foreach { Bus.unsubscribe(_, ctx.self) }
    } finally {
      req.user foreach { user =>
        try services.friends.onClientStop(user.id, ctx.self)
        finally users.disconnect(user, ctx.self)
      }
    }
  }

  def socketControl(state: State, msg: ClientCtrl): Behavior[ClientMsg] =
    msg match {

      case ClientCtrl.Broom(oldSeconds) =>
        if (state.lastPing < oldSeconds) Behaviors.stopped
        else Behaviors.same

      case ClientCtrl.Disconnect | ClientCtrl.RoomStop =>
        Behaviors.stopped

      case ClientCtrl.ApiDisconnect =>
        // handled by ApiActor only
        Behaviors.same

      case _: ClientCtrl.RoomKick =>
        // handled by StudyClientActor and TeamClientActor only
        Behaviors.same
    }

  def sitePing(state: State, deps: Deps, msg: ClientOut.Ping): State = {
    for { l <- msg.lag; u <- deps.req.user } deps.services.lag(u.id -> l)
    state.copy(lastPing = nowSeconds)
  }

  def globalReceive(
      state: State,
      deps: Deps,
      ctx: ActorContext[ClientMsg],
      msg: ClientOutSite,
  ): State = {

    import deps._

    msg match {

      case msg: ClientOut.Ping =>
        clientIn(ClientIn.Pong)
        sitePing(state, deps, msg)

      case ClientOut.Watch(gameIds) =>
        val (watched, evicted) = addWatchedGames(state.watchedGames, gameIds)
        if (evicted.nonEmpty) Sfens.unwatch(evicted, ctx.self)
        Sfens.watch(gameIds, ctx.self)
        state.copy(watchedGames = watched)

      case ClientOut.MoveLat =>
        Bus.subscribe(Bus.channel.mlat, ctx.self)
        state

      case ClientOut.Notified =>
        req.userId foreach services.notified.apply
        state

      case ClientOut.FollowingOnline =>
        req.userId foreach { services.friends.start(_, ctx.self, clientIn) }
        state

      case anaUsi: ClientOut.AnaUsi =>
        clientIn(Shogi(anaUsi))
        state

      case ClientOut.MsgType(dest) =>
        req.user foreach { orig =>
          deps.users.tellOne(dest, ClientIn.MsgType(orig.id))
        }
        state

      case ClientOut.SiteForward(payload) =>
        lilaIn.site(LilaIn.TellSri(req.sri, req.user.map(_.id), payload))
        state

      case ClientOut.UserForward(payload) =>
        req.user foreach { user =>
          lilaIn.site(LilaIn.TellUser(user.id, payload))
        }
        state

      case ClientOut.StormKey(key, pad) =>
        clientIn(ClientIn.StormKey(deps.services.stormSign(key, pad)))
        state

      case ClientOut.Ignore | ClientOut.Unexpected(_) | ClientOut.WrongHole =>
        state
    }
  }

  def clientInReceive(state: State, deps: Deps, msg: ClientIn): Option[State] =
    msg match {

      case msg: ClientIn.TourReminder =>
        if (state.tourReminded) None
        else {
          deps clientIn msg
          Some(state.copy(tourReminded = true))
        }

      case in: ClientIn =>
        deps clientIn in
        None
    }

  private def busChansOf(req: Req) =
    Bus.channel.all :: Bus.channel.sri(req.sri) :: req.flag.map(Bus.channel.flag).toList

  def Req(req: util.RequestHeader, sri: Sri, user: Option[User]): Req =
    Req(
      name = req.name,
      ip = req.ip,
      sri = sri,
      user = user,
      flag = req.flag,
    )

  case class Req(
      name: String,
      ip: Option[IpAddress],
      sri: Sri,
      flag: Option[Flag],
      user: Option[User],
  ) {
    def userId            = user.map(_.id)
    override def toString = s"${user.fold("Anon")(_.id)} $name"
  }

  case class Deps(
      clientIn: ClientEmit,
      req: Req,
      services: Services,
  ) {
    def lilaIn     = services.lila
    def users      = services.users
    def roomCrowd  = services.roomCrowd
    def roundCrowd = services.roundCrowd
    def keepAlive  = services.keepAlive
  }
}
