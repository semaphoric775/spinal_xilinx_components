package xilinx.vhdl

object Ast {

  sealed trait Direction
  object Direction {
    case object In    extends Direction
    case object Out   extends Direction
    case object InOut extends Direction
  }

  sealed trait RangeDir
  object RangeDir {
    case object Down extends RangeDir
    case object Up   extends RangeDir
  }

  sealed trait Expr
  object Expr {
    case class IntLit(value: Int)                    extends Expr
    case class FloatLit(value: Double)               extends Expr
    case class StrLit(value: String)                 extends Expr
    case class HexLit(value: String)                 extends Expr
    case class CharLit(value: Char)                  extends Expr
    case class Id(name: String)                      extends Expr
    case class BinOp(op: String, l: Expr, r: Expr)  extends Expr
    case class Neg(e: Expr)                          extends Expr
    case class Others(c: Char)                       extends Expr
    case class ToX01(id: String)                     extends Expr
  }

  case class Range(hi: Expr, dir: RangeDir, lo: Expr)

  sealed trait VhdlType
  object VhdlType {
    case object Bit                               extends VhdlType
    case class  BitVec(range: Option[Range])      extends VhdlType
    case object Bool                              extends VhdlType
    case object Int                               extends VhdlType
    case object Real                              extends VhdlType
    case object StdLogic                          extends VhdlType
    case class  StdLogicVec(range: Option[Range]) extends VhdlType
    case object Str                               extends VhdlType
    case object Time                              extends VhdlType
  }

  case class Port(
    name:    String,
    dir:     Direction,
    typ:     VhdlType,
    default: Option[Expr]
  )

  case class Component(
    name:     String,
    generics: List[Port],
    ports:    List[Port]
  )
}
