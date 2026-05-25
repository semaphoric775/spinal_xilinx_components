package xilinx.vhdl

import scala.collection.mutable.ListBuffer
import Ast._
import Token._

class Parser(tokens: Array[Token]) {
  private var pos = 0

  private def peek: Token = if (pos < tokens.length) tokens(pos) else EOF
  private def peekAhead(n: Int): Token = {
    val idx = pos + n
    if (idx < tokens.length) tokens(idx) else EOF
  }

  private def advance(): Token = { val t = peek; if (pos < tokens.length) pos += 1; t }

  private def expect(t: Token): Unit = {
    val got = advance()
    if (got != t) throw new RuntimeException(s"Expected $t but got $got (pos $pos)")
  }

  private def check(t: Token): Boolean = peek == t
  private def consume(t: Token): Boolean = if (peek == t) { advance(); true } else false

  def parseAll(): List[Component] = {
    skipToPackageBody()
    val comps = parseComponentList()
    comps
  }

  // Skip library/use clauses and 'package X is' header
  private def skipToPackageBody(): Unit = {
    while (!check(Package) && !check(EOF)) advance()
    if (consume(Package)) { advance(); expect(Is) }
  }

  private def parseComponentList(): List[Component] = {
    val comps = new ListBuffer[Component]()
    while (!check(End) && !check(EOF)) {
      peek match {
        case ComponentKw => comps += parseComponent()
        case Attribute => skipUntilSemi()
        case Signal    => skipUntilSemi()
        case _         => advance()
      }
    }
    comps.toList
  }

  private def skipUntilSemi(): Unit = {
    while (!check(Semi) && !check(EOF)) advance()
    consume(Semi)
  }

  private def parseComponent(): Component = {
    expect(ComponentKw)
    val name = advance() match {
      case Ident(s) => s
      case t => throw new RuntimeException(s"Expected component name, got $t")
    }
    consume(Is)
    val generics = if (check(Generic)) parseGenerics() else Nil
    val ports    = if (check(PortKw))  parsePorts()    else Nil
    // end component [NAME] ;
    expect(End)
    consume(ComponentKw)
    peek match { case Ident(_) => advance(); case _ => () }
    expect(Semi)
    Component(name, generics, ports)
  }

  private def parseGenerics(): List[Port] = {
    expect(Generic); expect(OpenP)
    val ps = parsePortList()
    expect(CloseP); expect(Semi)
    ps
  }

  private def parsePorts(): List[Port] = {
    expect(PortKw); expect(OpenP)
    val ps = parsePortList()
    expect(CloseP); expect(Semi)
    ps
  }

  private def parsePortList(): List[Port] = {
    val buf = new ListBuffer[Port]()
    buf += parsePortDecl()
    while (check(Semi)) {
      advance()                            // consume ';'
      if (!check(CloseP)) buf += parsePortDecl()  // allow trailing ';'
    }
    buf.toList
  }

  private def parsePortDecl(): Port = {
    val name = advance() match {
      case Ident(s) => s
      case t => throw new RuntimeException(s"Expected port name, got $t")
    }
    expect(Colon)
    val dir = parseDirection()
    val typ = parseType()
    val default = if (consume(ColonEq)) Some(parseExprOrOthers()) else None
    // optional time unit suffix
    consume(Ns); consume(Ps)
    Port(name, dir, typ, default)
  }

  private def parseDirection(): Direction = peek match {
    case DirIn    => advance(); Direction.In
    case DirInOut => advance(); Direction.InOut
    case DirOut   => advance(); Direction.Out
    case _        => Direction.In  // implicit In, don't consume
  }

  private def parseType(): VhdlType = advance() match {
    case TStdLogic    => VhdlType.StdLogic
    case TStdLogicVec => VhdlType.StdLogicVec(parseRange())
    case TBit         => VhdlType.Bit
    case TBitVec      => VhdlType.BitVec(parseRange())
    case TInteger     => VhdlType.Int
    case TReal        => VhdlType.Real
    case TBoolean     => VhdlType.Bool
    case TString      => VhdlType.Str
    case TTime        => VhdlType.Time
    case t => throw new RuntimeException(s"Unknown VHDL type token: $t (pos $pos)")
  }

  private def parseRange(): Option[Range] = {
    if (!check(OpenP)) return None
    expect(OpenP)
    val e1  = parseExpr()
    val dir = advance() match {
      case Downto => RangeDir.Down
      case To     => RangeDir.Up
      case t => throw new RuntimeException(s"Expected downto/to in range, got $t")
    }
    val e2 = parseExpr()
    expect(CloseP)
    val (hi, lo) = if (dir == RangeDir.Down) (e1, e2) else (e2, e1)
    Some(Range(hi, dir, lo))
  }

  // Parses an expression or VHDL-special forms (others, to_x01)
  private def parseExprOrOthers(): Expr = {
    if (check(ToX01)) {
      advance()
      expect(OpenP)
      val id = advance() match {
        case Ident(s) => s
        case t => throw new RuntimeException(s"Expected ident in to_x01, got $t")
      }
      expect(CloseP)
      Expr.ToX01(id)
    } else if (check(OpenP) && peekAhead(1) == Others) {
      advance()           // consume '('
      advance()           // consume 'others'
      expect(Arrow)
      val c = advance() match {
        case CharTok(c) => c
        case t => throw new RuntimeException(s"Expected char in others, got $t")
      }
      expect(CloseP)
      Expr.Others(c)
    } else {
      parseExpr()
    }
  }

  // Expression parser with operator precedence
  private def parseExpr(): Expr = parseAddSub()

  private def parseAddSub(): Expr = {
    var e = parseMulDiv()
    var continue = true
    while (continue) peek match {
      case Plus  => advance(); e = Expr.BinOp("+", e, parseMulDiv())
      case Minus => advance(); e = Expr.BinOp("-", e, parseMulDiv())
      case Amp   => advance(); e = Expr.BinOp("&", e, parseMulDiv())
      case _     => continue = false
    }
    e
  }

  private def parseMulDiv(): Expr = {
    var e = parseUnary()
    var continue = true
    while (continue) peek match {
      case Star  => advance(); e = Expr.BinOp("*", e, parseUnary())
      case Slash => advance(); e = Expr.BinOp("/", e, parseUnary())
      case _     => continue = false
    }
    e
  }

  private def parseUnary(): Expr = peek match {
    case Minus => advance(); Expr.Neg(parsePrimary())
    case _     => parsePrimary()
  }

  private def parsePrimary(): Expr = advance() match {
    case IntTok(v)  => Expr.IntLit(v)
    case RealTok(v) => Expr.FloatLit(v)
    case StrTok(s)  => Expr.StrLit(s)
    case HexTok(s)  => Expr.HexLit(s)
    case CharTok(c) => Expr.CharLit(c)
    case Ident(s)   => Expr.Id(s)
    case OpenP =>
      val e = parseExpr()
      expect(CloseP)
      e
    case t => throw new RuntimeException(s"Unexpected token in expression: $t (pos $pos)")
  }
}

object Parser {
  def parse(input: String): List[Component] =
    new Parser(Lexer.tokenize(input)).parseAll()
}
