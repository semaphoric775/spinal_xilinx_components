package xilinx.vhdl

import scala.collection.mutable.ArrayBuffer

sealed trait Token
object Token {
  // Keywords
  case object ComponentKw extends Token
  case object Is          extends Token
  case object End         extends Token
  case object PortKw      extends Token
  case object Generic    extends Token
  case object DirIn      extends Token
  case object DirInOut   extends Token
  case object DirOut     extends Token
  case object Downto     extends Token
  case object To         extends Token
  case object Others     extends Token
  case object ToX01      extends Token
  case object Library    extends Token
  case object Use        extends Token
  case object Signal     extends Token
  case object Package    extends Token
  case object Attribute  extends Token
  case object Of         extends Token
  case object Ns         extends Token
  case object Ps         extends Token
  // Type keywords
  case object TStdLogic    extends Token
  case object TStdLogicVec extends Token
  case object TBit         extends Token
  case object TBitVec      extends Token
  case object TInteger     extends Token
  case object TReal        extends Token
  case object TBoolean     extends Token
  case object TString      extends Token
  case object TTime        extends Token
  // Punctuation
  case object Semi    extends Token
  case object Colon   extends Token
  case object ColonEq extends Token  // :=
  case object OpenP   extends Token
  case object CloseP  extends Token
  case object Dot     extends Token
  case object Equals  extends Token
  case object Arrow   extends Token  // =>
  case object Plus    extends Token
  case object Minus   extends Token
  case object Star    extends Token
  case object Slash   extends Token
  case object Amp     extends Token  // &
  // Value tokens
  case class Ident(s: String)   extends Token
  case class IntTok(v: Int)     extends Token
  case class RealTok(v: Double) extends Token
  case class StrTok(s: String)  extends Token
  case class HexTok(s: String)  extends Token
  case class CharTok(c: Char)   extends Token
  case object EOF extends Token
}

object Lexer {
  private val keywords: Map[String, Token] = Map(
    "component"        -> Token.ComponentKw,
    "is"               -> Token.Is,
    "end"              -> Token.End,
    "port"             -> Token.PortKw,
    "generic"          -> Token.Generic,
    "in"               -> Token.DirIn,
    "inout"            -> Token.DirInOut,
    "out"              -> Token.DirOut,
    "downto"           -> Token.Downto,
    "to"               -> Token.To,
    "others"           -> Token.Others,
    "to_x01"           -> Token.ToX01,
    "library"          -> Token.Library,
    "use"              -> Token.Use,
    "signal"           -> Token.Signal,
    "package"          -> Token.Package,
    "attribute"        -> Token.Attribute,
    "of"               -> Token.Of,
    "ns"               -> Token.Ns,
    "ps"               -> Token.Ps,
    "std_logic"        -> Token.TStdLogic,
    "std_ulogic"       -> Token.TStdLogic,
    "std_logic_vector" -> Token.TStdLogicVec,
    "integer"          -> Token.TInteger,
    "real"             -> Token.TReal,
    "boolean"          -> Token.TBoolean,
    "string"           -> Token.TString,
    "bit"              -> Token.TBit,
    "bit_vector"       -> Token.TBitVec,
    "time"             -> Token.TTime
  )

  def tokenize(input: String): Array[Token] = {
    val buf   = new ArrayBuffer[Token]()
    val chars = input.toCharArray
    var i     = 0

    while (i < chars.length) {
      val c = chars(i)
      c match {
        case ' ' | '\t' | '\r' | '\n' =>
          i += 1

        case '-' if i + 1 < chars.length && chars(i + 1) == '-' =>
          while (i < chars.length && chars(i) != '\n') i += 1

        case ';' => buf += Token.Semi;   i += 1
        case '(' => buf += Token.OpenP;  i += 1
        case ')' => buf += Token.CloseP; i += 1
        case '.' => buf += Token.Dot;    i += 1
        case '+' => buf += Token.Plus;   i += 1
        case '*' => buf += Token.Star;   i += 1
        case '/' => buf += Token.Slash;  i += 1
        case '&' => buf += Token.Amp;    i += 1

        case '=' =>
          if (i + 1 < chars.length && chars(i + 1) == '>') { buf += Token.Arrow;  i += 2 }
          else                                               { buf += Token.Equals; i += 1 }

        case ':' =>
          if (i + 1 < chars.length && chars(i + 1) == '=') { buf += Token.ColonEq; i += 2 }
          else                                               { buf += Token.Colon;   i += 1 }

        case '-' => buf += Token.Minus; i += 1

        case '"' =>
          i += 1
          val sb = new StringBuilder
          while (i < chars.length && chars(i) != '"') { sb += chars(i); i += 1 }
          i += 1
          buf += Token.StrTok(sb.toString)

        case '\'' =>
          if (i + 2 < chars.length && chars(i + 2) == '\'') {
            buf += Token.CharTok(chars(i + 1)); i += 3
          } else i += 1

        case d if d.isDigit =>
          val start = i
          while (i < chars.length && chars(i).isDigit) i += 1
          val isFloat = i < chars.length && chars(i) == '.'
          if (isFloat) {
            i += 1
            while (i < chars.length && chars(i).isDigit) i += 1
            if (i < chars.length && (chars(i) == 'e' || chars(i) == 'E')) {
              i += 1
              while (i < chars.length && chars(i).isDigit) i += 1
            }
            buf += Token.RealTok(new String(chars, start, i - start).toDouble)
          } else {
            buf += Token.IntTok(new String(chars, start, i - start).toInt)
          }

        case alpha if alpha.isLetter =>
          // Hex literal: X"..." or x"..."
          if ((alpha == 'X' || alpha == 'x') && i + 1 < chars.length && chars(i + 1) == '"') {
            i += 2
            val sb = new StringBuilder
            while (i < chars.length && chars(i) != '"') {
              if (chars(i) != '_') sb += chars(i)
              i += 1
            }
            i += 1
            buf += Token.HexTok(sb.toString)
          } else {
            val start = i
            while (i < chars.length && (chars(i).isLetterOrDigit || chars(i) == '_')) i += 1
            val raw  = new String(chars, start, i - start)
            val low  = raw.toLowerCase
            buf += keywords.getOrElse(low, Token.Ident(raw))
          }

        case _ => i += 1
      }
    }

    buf += Token.EOF
    buf.toArray
  }
}
