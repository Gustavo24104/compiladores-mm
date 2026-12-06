import Scanner.LexScanner;
import ast.NoInicial;
import parserLL1.ParserLL1;
import visitor.CodeGenVisitor;
import visitor.SourcePrinterVisitor;
import visitor.SymbolTableVisitor;
import visitor.TypeCheckerVisitor;

public class main {
    static void main() {
        String input = """
        void main() {
            for(int i = 0; i < 67; i += 1;) {
                print(67);
            }
        }
""";
        ParserLL1 pl1 = new ParserLL1(new LexScanner(input));

        NoInicial root = pl1.parse$();
        if (root == null) {
            System.out.println("Compilação interrompida.");
            return;
        }

        SourcePrinterVisitor sp = new SourcePrinterVisitor();
        System.out.println(root.accept(sp));

//        TreePrinterVisitor tpv = new TreePrinterVisitor();
//        root.accept(tpv);
//        System.out.println(tpv.getResult());

        SymbolTableVisitor stv = new SymbolTableVisitor();
        root.accept(stv);
        stv.printErrors();


        TypeCheckerVisitor tcv = new TypeCheckerVisitor();
        root.accept(tcv);
        tcv.printMensagens();

        if (pl1.houveErro() || !stv.getErros().isEmpty() || !tcv.getErros().isEmpty()) {
            System.out.println("Compilação interrompida: o gerador de código não será executado.");
            return;
        }
        CodeGenVisitor cgv = new CodeGenVisitor();
        root.accept(cgv);
        System.out.println(cgv.listing());
    }
}
