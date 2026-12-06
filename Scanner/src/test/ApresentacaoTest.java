package test;

import CodeGeneration.TamInterpreter;
import Scanner.LexScanner;
import ast.NoInicial;
import org.junit.jupiter.api.Test;
import parserLL1.ParserLL1;
import visitor.CodeGenVisitor;
import visitor.SymbolTableVisitor;
import visitor.TypeCheckerVisitor;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;

import static org.junit.jupiter.api.Assertions.*;

public class ApresentacaoTest {

    private static class Resultado {
        String saida;
        boolean erroParser;
        SymbolTableVisitor simbolos = new SymbolTableVisitor();
        TypeCheckerVisitor tipos = new TypeCheckerVisitor();
        String execucao;

        boolean bloqueada() {
            return erroParser || !simbolos.getErros().isEmpty() || !tipos.getErros().isEmpty();
        }
    }

    private static Resultado compilar(String arquivo) throws IOException {
        String codigo = Files.readString(TypeCheckerVisitorTest.RAIZ.resolve("apresentacao").resolve(arquivo));
        Resultado r = new Resultado();
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        PrintStream antigo = System.out;
        NoInicial ast = null;
        System.setOut(new PrintStream(baos));
        try {
            System.out.println("\n--- " + arquivo + " --- \n");
            ParserLL1 parser = new ParserLL1(new LexScanner(codigo));
            ast = parser.parse$();
            r.erroParser = parser.houveErro();
            if (ast == null) {
                System.out.println("Compilação interrompida.");
                return r;
            }
            ast.accept(r.simbolos);
            r.simbolos.printErrors();

            ast.accept(r.tipos);
            r.tipos.printMensagens();

            if (r.bloqueada()) {
                System.out.println("Compilação interrompida: o gerador de código não será executado.");
            } else {
                CodeGenVisitor gerador = new CodeGenVisitor();
                ast.accept(gerador);
                String codigoTAM = gerador.listing();

                System.out.println("Código TAM: ");
                System.out.println(codigoTAM);

                System.out.println("Começando execução...");
                TamInterpreter.Result res = new TamInterpreter().run(codigoTAM);
                System.out.println(res.output());
                r.execucao = res.output().replace("\r\n", "\n").strip();
            }
        } finally {
            System.setOut(antigo);
            r.saida = baos.toString();
            System.out.print(r.saida);
        }
        assertNotNull(ast);
        return r;
    }

    @Test
    void erroLexico() throws IOException {
        Resultado r = compilar("erro_lexico.txt");
        assertTrue(r.saida.contains("Erro lexico! Caractere inesperado na linha 3"));
        assertTrue(r.erroParser);
        assertTrue(r.bloqueada());
        assertNull(r.execucao);
    }

    @Test
    void erroSintatico() throws IOException {
        Resultado r = compilar("erro_sintatico.txt");
        assertFalse(r.saida.contains("Erro lexico"));
        assertTrue(r.saida.contains("Esperado: FECHA_PARENTESES"));
        assertTrue(r.erroParser);
        assertTrue(r.bloqueada());
        assertNull(r.execucao);
    }

    @Test
    void erroSemantico() throws IOException {
        Resultado r = compilar("erro_semantico.txt");
        assertFalse(r.erroParser);
        assertEquals(1, r.simbolos.getErros().size());
        assertTrue(r.simbolos.getErros().get(0).contains("linha 4! x não foi declarado"));
        assertEquals(1, r.tipos.getErros().size());
        assertTrue(r.tipos.getErros().get(0).contains("linha 3! inicialização de 's': esperado string, veio int"));
        assertTrue(r.bloqueada());
        assertNull(r.execucao);
    }

    @Test
    void tresErrosNaMesmaPassada() throws IOException {
        Resultado r = compilar("tres_erros.txt");
        assertTrue(r.saida.contains("Erro lexico! Caractere inesperado na linha 3"));
        assertTrue(r.saida.contains("Esperado: FECHA_PARENTESES"));
        assertTrue(r.erroParser);
        assertEquals(1, r.simbolos.getErros().size());
        assertEquals(1, r.tipos.getErros().size());
        assertTrue(r.bloqueada());
        assertNull(r.execucao);
    }

    @Test
    void declaracoesEMain() throws IOException {
        Resultado r = compilar("declaracoes_main.txt");
        assertSemErros(r);
        assertEquals("10\n21\n0", r.execucao);
    }

    @Test
    void funcaoEMain() throws IOException {
        Resultado r = compilar("funcao_main.txt");
        assertSemErros(r);
        assertEquals("7\n17", r.execucao);
    }

    @Test
    void lacos() throws IOException {
        Resultado r = compilar("laco.txt");
        assertSemErros(r);
        assertEquals("1\n2\n3\n3\n2\n1", r.execucao);
    }

    private static void assertSemErros(Resultado r) {
        assertFalse(r.bloqueada());
        assertTrue(r.tipos.getAvisos().isEmpty());
    }
}
