package xilinx.vhdl

import Ast._

object Converter {

  private def hexToBinary(s: String): String =
    s.toUpperCase.map {
      case '0' => "0000"; case '1' => "0001"; case '2' => "0010"; case '3' => "0011"
      case '4' => "0100"; case '5' => "0101"; case '6' => "0110"; case '7' => "0111"
      case '8' => "1000"; case '9' => "1001"; case 'A' => "1010"; case 'B' => "1011"
      case 'C' => "1100"; case 'D' => "1101"; case 'E' => "1110"; case 'F' => "1111"
      case _   => "????"
    }.mkString

  // Render a VHDL expression as a Scala expression string.
  // Identifier references are left as-is (they refer to constructor parameters).
  def exprToScala(e: Expr): String = e match {
    case Expr.IntLit(v)       => v.toString
    case Expr.FloatLit(v)     => v.toString
    case Expr.StrLit(s)       => s""""$s""""
    case Expr.HexLit(s)       => s""""${hexToBinary(s)}""""
    case Expr.CharLit(c)      => s"'$c'"
    case Expr.Id(name)        => name
    case Expr.BinOp(op, l, r) => s"(${exprToScala(l)} $op ${exprToScala(r)})"
    case Expr.Neg(e)          => s"(-${exprToScala(e)})"
    case Expr.Others(c)       => s""""${"" + c}" * 0 /* (others => '$c') */"""
    case Expr.ToX01(id)       => id
  }

  // Try to evaluate an expression to a constant integer (for cleaner width output).
  private def evalConst(e: Expr): Option[Int] = e match {
    case Expr.IntLit(v)           => Some(v)
    case Expr.Neg(e)              => evalConst(e).map(-_)
    case Expr.BinOp("+", l, r)   => for (a <- evalConst(l); b <- evalConst(r)) yield a + b
    case Expr.BinOp("-", l, r)   => for (a <- evalConst(l); b <- evalConst(r)) yield a - b
    case Expr.BinOp("*", l, r)   => for (a <- evalConst(l); b <- evalConst(r)) yield a * b
    case Expr.BinOp("/", l, r)   => for (a <- evalConst(l); b <- evalConst(r); if b != 0) yield a / b
    case _                        => None
  }

  private def widthExpr(range: Range): String = {
    val Range(hi, _, lo) = range
    // If both bounds are constant, compute the width directly
    (evalConst(hi), evalConst(lo)) match {
      case (Some(h), Some(l)) => (h - l + 1).toString
      case _                  => s"((${exprToScala(hi)}) - (${exprToScala(lo)}) + 1)"
    }
  }

  // Scala type for a generic parameter
  private def genericScalaType(port: Port): String = port.typ match {
    case VhdlType.Int         => "Int"
    case VhdlType.Real        => "Double"
    case VhdlType.Bool        => "Boolean"
    case VhdlType.Str         => "String"
    case VhdlType.StdLogic
       | VhdlType.Bit         => "Char"
    case VhdlType.StdLogicVec(_)
       | VhdlType.BitVec(_)   => "String"
    case _                    => "Any"
  }

  // Default value for a generic parameter as a Scala literal
  private def genericDefault(port: Port): String = port.default match {
    case Some(e) => exprToScala(e)
    case None => port.typ match {
      case VhdlType.Int         => "0"
      case VhdlType.Real        => "0.0"
      case VhdlType.Bool        => "false"
      case VhdlType.Str         => "\"\""
      case VhdlType.StdLogic
         | VhdlType.Bit         => "'U'"
      case VhdlType.StdLogicVec(_)
         | VhdlType.BitVec(_)   => "\"\""
      case _                    => "null"
    }
  }

  // SpinalHDL signal type (inside the io Bundle)
  private def ioSpinalType(port: Port): String = {
    val base = port.typ match {
      case VhdlType.StdLogic | VhdlType.Bit =>
        "Bool()"
      case VhdlType.StdLogicVec(Some(r)) => s"Bits(${widthExpr(r)} bits)"
      case VhdlType.BitVec(Some(r))      => s"Bits(${widthExpr(r)} bits)"
      case VhdlType.StdLogicVec(None)    => "Bits(0 bits)"
      case VhdlType.BitVec(None)         => "Bits(0 bits)"
      case _ =>
        "Bool() // unsupported VHDL type"
    }
    port.dir match {
      case Direction.InOut => s"Analog($base)"
      case _               => base
    }
  }

  private def dirKeyword(dir: Direction): String = dir match {
    case Direction.In    => "in"
    case Direction.Out   => "out"
    case Direction.InOut => "inout"
  }

  def componentToScala(comp: Component): String = {
    val sb = new StringBuilder

    val hasGenerics = comp.generics.nonEmpty

    sb ++= s"class ${comp.name}"
    if (hasGenerics) {
      sb ++= "(\n"
      sb ++= comp.generics.zipWithIndex.map { case (g, idx) =>
        val comma = if (idx < comp.generics.length - 1) "," else ""
        s"    ${g.name}: ${genericScalaType(g)} = ${genericDefault(g)}$comma"
      }.mkString("\n")
      sb ++= "\n)"
    }
    sb ++= " extends BlackBox {\n"

    if (hasGenerics) {
      sb ++= "\n  val generic = new Generic {\n"
      comp.generics.foreach { g =>
        sb ++= s"    val ${g.name} = ${comp.name}.this.${g.name}\n"
      }
      sb ++= "  }\n"
    }

    sb ++= "\n  val io = new Bundle {\n"
    comp.ports.foreach { p =>
      sb ++= s"    val ${p.name} = ${dirKeyword(p.dir)}(${ioSpinalType(p)})\n"
    }
    sb ++= "  }\n"

    sb ++= "\n  noIoPrefix()\n"
    sb ++= "}\n"

    sb.toString
  }
}
