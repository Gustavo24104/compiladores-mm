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
        
        void printDouble(int x){
            print(doubleIt(x * 2));
        }
        
        int doubleIt(int n) {
            return n * 2;
        }
        
        void main() {
            int a = 2;
            printDouble(a);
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
