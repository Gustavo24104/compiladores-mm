package test;

import Scanner.LexScanner;
import ast.NoInicial;
import org.junit.jupiter.api.Test;
import parserLL1.ParserLL1;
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
    }

    private static Resultado compilar(String arquivo) throws IOException {
        String codigo = Files.readString(TypeCheckerVisitorTest.RAIZ.resolve("apresentacao").resolve(arquivo));
        Resultado r = new Resultado();
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        PrintStream antigo = System.out;
        System.setOut(new PrintStream(baos));
        try {
            ParserLL1 parser = new ParserLL1(new LexScanner(codigo));
            NoInicial ast = parser.parse$();
            r.erroParser = parser.houveErro();
            assertNotNull(ast);
            ast.accept(r.simbolos);
            ast.accept(r.tipos);
        } finally {
            System.setOut(antigo);
        }
        r.saida = baos.toString();
        return r;
    }

    @Test
    void erroLexico() throws IOException {
        Resultado r = compilar("erro_lexico.txt");
        assertTrue(r.saida.contains("Erro lexico! Caractere inesperado na linha 3"));
        assertTrue(r.erroParser);
    }

    @Test
    void erroSintatico() throws IOException {
        Resultado r = compilar("erro_sintatico.txt");
        assertFalse(r.saida.contains("Erro lexico"));
        assertTrue(r.saida.contains("Esperado: FECHA_PARENTESES"));
        assertTrue(r.erroParser);
    }

    @Test
    void erroSemantico() throws IOException {
        Resultado r = compilar("erro_semantico.txt");
        assertFalse(r.erroParser);
        assertEquals(1, r.simbolos.getErros().size());
        assertTrue(r.simbolos.getErros().get(0).contains("linha 4! x não foi declarado"));
        assertEquals(1, r.tipos.getErros().size());
        assertTrue(r.tipos.getErros().get(0).contains("linha 3! inicialização de 's': esperado string, veio int"));
    }

    @Test
    void tresErrosNaMesmaPassada() throws IOException {
        Resultado r = compilar("tres_erros.txt");
        assertTrue(r.saida.contains("Erro lexico! Caractere inesperado na linha 3"));
        assertTrue(r.saida.contains("Esperado: FECHA_PARENTESES"));
        assertTrue(r.erroParser);
        assertEquals(1, r.simbolos.getErros().size());
        assertEquals(1, r.tipos.getErros().size());
    }

    @Test
    void declaracoesEMain() throws IOException {
        assertSemErros(compilar("declaracoes_main.txt"));
    }

    @Test
    void funcaoEMain() throws IOException {
        assertSemErros(compilar("funcao_main.txt"));
    }

    private static void assertSemErros(Resultado r) {
        assertFalse(r.erroParser);
        assertTrue(r.simbolos.getErros().isEmpty());
        assertTrue(r.tipos.getErros().isEmpty());
        assertTrue(r.tipos.getAvisos().isEmpty());
    }
}
