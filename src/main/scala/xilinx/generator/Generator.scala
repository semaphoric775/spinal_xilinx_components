package xilinx.generator

import xilinx.vhdl.{Parser, Converter}
import java.io.{File, PrintWriter}
import scala.util.{Try, Failure, Success}
import scala.util.matching.Regex

object Generator {

  private val Usage =
    """Usage: generator <command> [options] [file]
      |
      |Commands:
      |  generate    Generate SpinalHDL BlackBox classes from a VHDL VCOMP file
      |  list        List component names matching the filter
      |
      |Options:
      |  -p, --package <pkg>   Scala package name  (default: xilinx.unisim)
      |  -f, --filter <regex>  Regex filter for component names (repeatable)
      |  -s, --split           Write one .scala file per component
      |  [file]                VHDL input file (reads stdin if omitted)
      |""".stripMargin

  def main(args: Array[String]): Unit = {
    if (args.isEmpty) { println(Usage); sys.exit(1) }

    val (command, rest) = (args.head, args.tail)

    command match {
      case "generate" => runGenerate(rest)
      case "list"     => runList(rest)
      case _          => println(s"Unknown command: $command\n$Usage"); sys.exit(1)
    }
  }

  private def parseArgs(args: Array[String]): (String, List[Regex], Boolean, Option[String]) = {
    var pkg     = "xilinx.unisim"
    var filters = List.empty[Regex]
    var split   = false
    var file    = Option.empty[String]

    var i = 0
    while (i < args.length) {
      args(i) match {
        case "-p" | "--package" => pkg = args(i + 1); i += 2
        case "-f" | "--filter"  => filters = filters :+ args(i + 1).r; i += 2
        case "-s" | "--split"   => split = true; i += 1
        case f                  => file = Some(f); i += 1
      }
    }

    val effectiveFilters = if (filters.isEmpty) List(".*".r) else filters
    (pkg, effectiveFilters, split, file)
  }

  private def readVhdl(file: Option[String]): String = file match {
    case Some(path) => scala.io.Source.fromFile(path, "ISO-8859-1").mkString
    case None       => scala.io.Source.stdin.mkString
  }

  private def matchesAny(name: String, filters: List[Regex]): Boolean =
    filters.exists(_.findFirstIn(name).isDefined)

  private def runGenerate(args: Array[String]): Unit = {
    val (pkg, filters, split, file) = parseArgs(args)

    val vhdl = readVhdl(file)
    val components = Try(Parser.parse(vhdl)) match {
      case Success(cs) => cs
      case Failure(e)  => System.err.println(s"Parse error: ${e.getMessage}"); sys.exit(1)
    }

    val matched = components.filter(c => matchesAny(c.name, filters))

    if (split) {
      matched.foreach { comp =>
        val out = new PrintWriter(new File(s"${comp.name}.scala"))
        try {
          out.println(s"package $pkg")
          out.println()
          out.println("import spinal.core._")
          out.println()
          out.print(Converter.componentToScala(comp))
        } finally out.close()
        System.err.println(s"Wrote ${comp.name}.scala")
      }
    } else {
      println(s"package $pkg")
      println()
      println("import spinal.core._")
      println()
      matched.foreach { comp =>
        print(Converter.componentToScala(comp))
        println()
      }
    }
  }

  private def runList(args: Array[String]): Unit = {
    val (_, filters, _, file) = parseArgs(args)
    val vhdl = readVhdl(file)
    val components = Try(Parser.parse(vhdl)) match {
      case Success(cs) => cs
      case Failure(e)  => System.err.println(s"Parse error: ${e.getMessage}"); sys.exit(1)
    }
    components
      .filter(c => matchesAny(c.name, filters))
      .foreach(c => println(c.name))
  }
}
