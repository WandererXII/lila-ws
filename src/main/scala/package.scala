package lila

import akka.actor.typed.ActorRef
import akka.actor.typed.ActorSystem
import akka.actor.typed.Behavior

package object ws {

  type Emit[A] = Function[A, Unit]

  type ClientSystem   = ActorSystem[Clients.Control]
  type ClientBehavior = Behavior[ipc.ClientMsg]
  type Client         = ActorRef[ipc.ClientMsg]
  type ClientEmit     = Emit[ipc.ClientIn]

  @inline implicit def toAugmentedAny(a: Any): AugmentedAny = new AugmentedAny(a)

}

package ws {
  final class AugmentedAny(private val self: Any) extends AnyVal {

    // sugar for -Wvalue-discard
    @scala.annotation.nowarn
    def unit: Unit = ()
  }
}
