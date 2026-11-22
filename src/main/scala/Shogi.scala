package lila.ws

import play.api.libs.json._

import shogi.format.forsyth.Sfen
import shogi.format.usi.Usi
import shogi.format.usi.UsiCharPair

import lila.ws.ipc._

object Shogi {

  def apply(req: ClientOut.AnaUsi): ClientIn = {
    Monitor.time(_.shogiMoveTime) {
      shogi
        .Position(Some(req.sfen), req.variant)(req.usi)
        .toOption
        .map(makeNode(_, req.usi, req.path, req.chapterId))
        .getOrElse(ClientIn.StepFailure)
    }
  }

  private def makeNode(
      pos: shogi.Position,
      usi: Usi,
      path: Path,
      chapterId: Option[ChapterId],
  ): ClientIn.Node = {
    ClientIn.Node(
      path = path,
      id = UsiCharPair(usi, pos.variant),
      ply = pos.plies,
      usi = usi,
      sfen = pos.toSfen,
      check = pos.check,
      chapterId = chapterId,
    )
  }

  object json {
    implicit val sfenWrite: Writes[Sfen] = Writes[Sfen] { sfen => JsString(sfen.value) }
    implicit val pathWrite: Writes[Path] = Writes[Path] { path => JsString(path.value) }
    implicit val usiWrite: Writes[Usi]   = Writes[Usi] { usi => JsString(usi.usi) }
    implicit val usiCharPairWrite: Writes[UsiCharPair] = Writes[UsiCharPair] { ucp =>
      JsString(ucp.toString)
    }
    implicit val chapterIdWrite: Writes[ChapterId] = Writes[ChapterId] { ch => JsString(ch.value) }
  }
}
