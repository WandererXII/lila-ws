package lila.ws

import scala.concurrent.Future

import akka.actor.typed.Behavior
import akka.actor.typed.PostStop
import akka.actor.typed.scaladsl.Behaviors
import play.api.libs.json.JsValue

import lila.ws.ipc._

object StudyClientActor {

  import ClientActor._

  case class State(
      room: RoomActor.State,
      canPalantir: User => Future[Boolean],
      site: ClientActor.State = ClientActor.State(),
  )

  def start(
      roomState: RoomActor.State,
      fromVersion: Option[SocketVersion],
      canPalantir: User => Future[Boolean],
  )(
      deps: Deps,
  ): Behavior[ClientMsg] =
    Behaviors.setup { ctx =>
      RoomActor.onStart(roomState, fromVersion, deps, ctx)
      apply(State(roomState, canPalantir), deps)
    }

  private def apply(state: State, deps: Deps): Behavior[ClientMsg] =
    Behaviors
      .receive[ClientMsg] { (ctx, msg) =>
        import deps._

        def forward(payload: JsValue): Unit =
          lilaIn.study(
            LilaIn.TellRoomSri(state.room.id, LilaIn.TellSri(req.sri, req.user.map(_.id), payload)),
          )

        def receive: PartialFunction[ClientMsg, Behavior[ClientMsg]] = {

          case in: ClientIn =>
            clientInReceive(state.site, deps, in) match {
              case None    => Behaviors.same
              case Some(s) => apply(state.copy(site = s), deps)
            }

          case ClientCtrl.Broom(oldSeconds) =>
            if (state.site.lastPing < oldSeconds) Behaviors.stopped
            else {
              keepAlive study state.room.id
              Behaviors.same
            }

          case ClientCtrl.RoomKick(roomId) =>
            if (roomId == state.room.id) Behaviors.stopped
            else Behaviors.same

          case ctrl: ClientCtrl => socketControl(state.site, ctrl)

          case ClientOut.StudyForward(payload) =>
            forward(payload)
            Behaviors.same

          case anaUsi: ClientOut.AnaUsi =>
            clientIn(Shogi(anaUsi))
            forward(anaUsi.payload)
            Behaviors.same

          case ClientOut.PalantirPing =>
            Palantir.onPing(state.room, req.user, state.canPalantir)(clientIn)(ctx.executionContext)
            Behaviors.same

          // default receive (site)
          case siteMsg: ClientOutSite =>
            val siteState = globalReceive(state.site, deps, ctx, siteMsg)
            if (siteState == state.site) Behaviors.same
            else apply(state.copy(site = siteState), deps)

          case _ =>
            Monitor.clientOutUnhandled("study").increment()
            Behaviors.same
        }

        RoomActor.receive(state.room, deps).lift(msg).fold(receive(msg)) { case (newState, emit) =>
          emit foreach lilaIn.study
          newState.fold(Behaviors.same[ClientMsg]) { roomState =>
            apply(state.copy(room = roomState), deps)
          }
        }

      }
      .receiveSignal { case (ctx, PostStop) =>
        onStop(state.site, deps, ctx)
        RoomActor.onStop(state.room, deps, ctx)
        Behaviors.same
      }
}
