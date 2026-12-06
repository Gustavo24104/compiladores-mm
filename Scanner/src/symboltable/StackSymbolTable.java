package symboltable;

import ast.BlocoDecl;
import ast.DeclFunc;
import ast.ParamNo;
import ast.Tipo;

import java.util.*;

public class StackSymbolTable implements SymbolTable {

    private final Deque<Map<String, Symbol>> scopes = new ArrayDeque<>();

    public StackSymbolTable() {
        openScope();
        // funcoes reservadas

        // funcoes reservadas.
        Tipo tipoVoid = new Tipo(-1, -1, "void");
        BlocoDecl placeholder = new BlocoDecl(-1, -1, null);

        // print
        ParamNo pnPrint = new ParamNo(-1, -1, "inteiro", new Tipo(-1, -1, "int"));
        List<ParamNo> ls = new ArrayList<>();
        ls.add(pnPrint);
        DeclFunc dcPrint = new DeclFunc(-1, -1, tipoVoid, "print", ls,
                placeholder);
        Symbol print = new Symbol("print", dcPrint, level(), tipoVoid);
        List<Tipo> tipos = new ArrayList<Tipo>();
        tipos.add(new Tipo(-1, -1, "int"));
        print.setParamTypes(tipos);
        declare(print);

        // read
        ParamNo pnRead = new ParamNo(-1, -1, "var", new Tipo(-1, -1, "id"));
        List<ParamNo> lss = new ArrayList<>();
        lss.add(pnRead);
        DeclFunc dcRead = new DeclFunc(-1, -1, tipoVoid, "print", lss, placeholder);
        Symbol read =  new Symbol("read", dcRead, level(), tipoVoid);
        tipos = new ArrayList<Tipo>();
        tipos.add(new Tipo(-1, -1, "id"));
        read.setParamTypes(tipos);
        declare(read);
    }


    @Override
    public void openScope() {
        scopes.push(new HashMap<>());
    }

    @Override
    public void closeScope() {
        if (!scopes.isEmpty()) {
            scopes.pop();
        }
    }

    @Override
    public int level() {
        return Math.max(0, scopes.size() - 1);
    }

    @Override
    public boolean declare(Symbol s) { // falso: já existe aqui
        if (scopes.isEmpty()) {
            openScope();
        }
        assert scopes.peek() != null;
        return scopes.peek().putIfAbsent(s.getName(), s) == null;
    }

    @Override
    public Symbol lookupLocal(String name) {
        if (scopes.isEmpty()) {
            return null;
        }
        return scopes.peek().get(name);
    }

    @Override
    public Symbol lookup(String name) {
        for (Map<String, Symbol> m : scopes) {
            Symbol s = m.get(name);
            if (s != null) {
                return s;
            }
        }
        return null;
    }
}