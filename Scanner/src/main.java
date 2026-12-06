import CodeGeneration.TamInterpreter;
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
        @funcao simples chamada pelo main
        int soma(int x, int y) {
          return x + y;
        }
        
        int fat(int n) {
            if(n < 1) {
                return 1;
            }
            return n * fat(n - 1);
        }
        
        void main() {
            int i;
            read(i);
            int res = fat(i);
            print(res);
        }
""";
        ParserLL1 pl1 = new ParserLL1(new LexScanner(input));

        NoInicial root = pl1.parse$();
        if (root == null) {
            System.out.println("Compilação interrompida.");
            return;
        }

//        SourcePrinterVisitor sp = new SourcePrinterVisitor();
//        System.out.println(root.accept(sp));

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
        String codigoTAM = cgv.listing();

        System.out.println("Código TAM: ");
        System.out.println(codigoTAM);

        System.out.println("Começando execução...");
        TamInterpreter ti = new TamInterpreter();
        TamInterpreter.Result res = ti.run(codigoTAM);

        System.out.println(res.output());
    }
}
