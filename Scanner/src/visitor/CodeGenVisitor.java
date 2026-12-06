package visitor;

import CodeGeneration.Emitter;
import CodeGeneration.Label;
import ast.*;
import symboltable.StackSymbolTable;
import symboltable.Symbol;
import symboltable.SymbolTable;

import java.util.*;

public class CodeGenVisitor implements Visitor<Void> {

    final Emitter e = new Emitter();
    final SymbolTable table = new StackSymbolTable();
    int next = 0;
    HashMap<String, Label> pending = new HashMap<>();

    int qtdArgs = 0; // pra ser usado no return, pra saber qtos args precisa tirar
    Tipo returnType = null;
    boolean empilhou = false; // pra valores de retorno descartados


//    public CodeGenVisitor(SymbolTable table) {
//        this.table = table;
//    }


    public String listing() {
        return e.listing();
    }

    private Symbol sym(NoIdentificador i) {
        i.setDecl(table.lookup(i.getName()));
        if(i.getDecl() == null) throw new RuntimeException("Nao declarado: " + i.getName());
        return i.getDecl();
    }

    private String reg(Symbol s) {
        if(s.getLevel() == 0) {
            return "SB";
        }
        return "LB"; // nao temos funcoes aninhadas, entao escopo eh "sempre" LB (exceto pra vars globais)
//        int k = table.level() - s.getLevel();
//        return k == 0 ? "LB" : "L" + k;
    }

    private String getOp(String op) {
        return switch (op) {
            case "+" -> "add";
            case "*" -> "mult";
            case "%" -> "mod";
            case "<=" -> "le";
            case ">=" -> "ge";
            case "!=" -> "ne";
            case "||" -> "or";
            case "-" -> "sub";
            case "/" -> "div";
            case "<" -> "lt";
            case ">" -> "gt";
            case "==" -> "eq";
            case "&&" -> "and";
            default -> throw new Error(op);
        };
    }


    @Override
    public Void visitBinExp(BinExp node) {
        String op = node.getOp();
        if(op.equals("&&") || op.equals("||")) {
            return curtoCircuito(node);
        }
        node.getLeft().accept(this);
        node.getRight().accept(this);
        if(op.equals("==") || op.equals("!=")) {
            e.emit("LOADL", 0, null, 1);
        }
        e.prim(getOp(op));
        return null;
    }

    public Void curtoCircuito(BinExp b) {
        boolean ehAnd = b.getOp().equals("&&");
        Label curto = e.newLabel();
        Label fim = e.newLabel();
        b.getLeft().accept(this);
        e.emitJump("JUMPIF", ehAnd ? 0 : 1, curto);
        b.getRight().accept(this);
        e.emitJump("JUMP", 0, fim);
        e.place(curto);
        e.emit("LOADL", 0, null, ehAnd ? 0 : 1);
        e.place(fim);
        return null;
    }

    @Override
    public Void visitUnaryExp(UnaryExp node) {
        node.getTerm().accept(this);
        e.prim(node.getOp().equals("!") ? "not" : "neg");
        return null;
    }

    @Override
    public Void visitConstExp(ConstExp node) {
        if(node.getType().getTipo().equals("int") ) {
            e.emit("LOADL", 0, null, (int) node.getValue());
        } else if(node.getType().getTipo().equals("bool")) {
            e.emit("LOADL", 0, null,
                    (boolean) node.getValue() ? 1 : 0);
        }

        else {
            System.out.println(node.getType().getTipo() + " Nao implementado!");
        }
        return null;
    }


    @Override
    public Void visitAtribExp(AtribExp node) { //TODO: implementar +=. -= etc
        Symbol s = sym((NoIdentificador) node.getId()); // teoricamente sempre vai ser NoIdentificador (se nao fosse teria dado erro antes)

        if(!node.getOp().equals("=")) { // ent preciso fazer uma operação
            e.emit("LOAD", 1, reg(s), s.getOffset()); // primeiro carrega a variavel
            node.getValue().accept(this);
            e.prim(getOp(node.getOp().substring(0, 1))); // dps faz a operacao q ela precisa
            // note q so precisa do primeiro caractere pra descobrir a operacao
        } else {
            node.getValue().accept(this);
        }

        e.emit("STORE", 1, reg(s), s.getOffset());
        return null;
    }

    @Override
    public Void visitChamadaExp(ChamadaExp node) {

        // funcoes primitivas
        if(node.getId().getName().equals("print")) {
            for(Exp e : node.getArgs()) {
                e.accept(this);
            } // teoricamente eh so 1
            e.prim("putint");
            e.prim("puteol");
            empilhou = false;
            return null;
        }
        else if(node.getId().getName().equals("read")) {
            Symbol s = sym((NoIdentificador) node.getArgs().getFirst()); // tem q ser sempre id (checado na tabela de simbolos)
            e.emit("LOADA", 0, reg(s), s.getOffset());
            e.prim("getint");
            empilhou = false;
            return null;
        }

        // carrega args
        for(Exp e : node.getArgs()) {
            e.accept(this);
        }
        Symbol s = table.lookup(node.getId().getName());
        // declara variaveis
//        for(s : s.get)

        Label l;
        if (s != null) {
            l = new Label();
            l.setAddress(s.getOffset());
        } else {
            l = pending.computeIfAbsent(node.getId().getName(), k -> e.newLabel());
        }
        e.emitCall("SB", l); // funcoes sempre globais
        empilhou = node.getTipo() != null
                && !node.getTipo().getTipo().equalsIgnoreCase("void");

        return null;
    }

    @Override
    public Void visitDeclVarGlobal(DeclVarGlobal node) {
        Exp atrib = node.getAtrib();
        if(atrib != null) {
            atrib.accept(this);
        } else {
            e.emit("PUSH", 0, null, 1);
        }
        Symbol s = new Symbol(node.getId(), node, table.level(), node.getType());
        s.setOffset(next++);
        table.declare(s);
        return null;
    }

    @Override
    public Void visitDeclVarLocal(DeclVarLocal node) {
        Exp atrib = node.getAtrib();
        if(atrib != null) {
            atrib.accept(this);
        } else {
            e.emit("PUSH", 0, null, 1);
        }
        Symbol s = new Symbol(node.getId(), node, table.level(), node.getType());
        s.setOffset(next++);
        table.declare(s);
        return null;
    }

    @Override
    public Void visitDeclFunc(DeclFunc node) {
        Symbol s = new Symbol(node.getId(), node, table.level(), node.getType());
        s.setParamTypes(node.getParams().stream().map(ParamNo::getType).toList());
        table.declare(s); // nao redeclara pq foi verificado anteriormente

        table.openScope();
        int savedNext = next;
        next = 3;

        // carregar parametros
        int t = node.getParams().size();
        qtdArgs = t;
        returnType = node.getType();
        // nao fiz no visitor do parametros pq nao teria como saber qual offset usaria
        for(int i = 0; i < t; ++i ) {
            ParamNo p = node.getParams().get(i);
            Symbol newSymbol = new Symbol(p.getId(), p, table.level(), p.getType());
            newSymbol.setOffset(i - t);
            table.declare(newSymbol);
        }
        // backpatching
        Label entrada = pending.containsKey(node.getId()) ? pending.get(node.getId())
                : e.newLabel();

        Label pulo = e.newLabel();
        e.emitJump("JUMP", 0, pulo);
        // EMITIR ENTRADA
        e.place(entrada);
        s.setOffset(entrada.getAddress());

        node.getCorpo().accept(this);
        // EMITIR RETURN
        if(node.getType().getTipo().equals("void")) {
            // 'return' nao eh obrigatorio pra void em codigo...
            // ...mas pode ser que alguem tenha colocado antes (no corpo) ou que nao tenha
            // ai colocar um return sempre no final pra garantir (return extra nao da problema)
            e.emit("RETURN", 0, null, t);
            // n=0 pq eh void (entao nao retorna nada)
        }

        e.place(pulo);
        next = savedNext;
        table.closeScope();

        return null;
    }

    @Override
    public Void visitIfDecl(IfDecl node) {
        Label g = e.newLabel();
        Label h = e.newLabel();
        node.getCondicao().accept(this);
        e.emitJump("JUMPIF", 0, g);
        table.openScope();
        node.getThenDecl().accept(this);
        table.closeScope();

        if(node.getElseDecl() != null) {
            e.emitJump("JUMP", 0, h);
            e.place(g);
            node.getElseDecl().accept(this);
            e.place(h);
        } else {
            e.place(g);
        }
        return null;
    }

    @Override
    public Void visitElseDecl(ElseDecl node) {
        if(node.getIfDecl() != null) {
            node.getIfDecl().accept(this);
            return null;
        }
        table.openScope();
        node.getCorpo().accept(this);
        table.closeScope();
        return null;
    }

    @Override
    public Void visitWhileDecl(WhileDecl node) {
        table.openScope();
        Label g = e.newLabel();
        Label h = e.newLabel();
        e.emitJump("JUMP", 0, h);
        e.place(g);

        node.getCorpo().accept(this);

        e.place(h);
        node.getCondicao().accept(this);
        e.emitJump("JUMPIF", 1, g);
        table.closeScope();
        return null;
    }

    @Override
    public Void visitForDecl(ForDecl node) {
        table.openScope();
        int antes = next;

        if(node.getInit() != null) {
            node.getInit().accept(this);
        }
        Label teste = e.newLabel();
        Label corpo = e.newLabel();
        e.emitJump("JUMP", 0, teste);
        e.place(corpo);
        node.getCorpo().accept(this);
        node.getAtrib().accept(this); // "incremento" ao final
        e.place(teste);
        node.getCondicao().accept(this);
        e.emitJump("JUMPIF", 1, corpo);

        int s = next - antes;
        if (s > 0) e.emit("POP", 0, null, s);

        next = antes;
        table.closeScope();

        return null;
    }

    @Override
    public Void visitBlocoDecl(BlocoDecl node) {
        // TODO: nao sei se precisa abrir escopo nao...
        int antes = next;
        for(No n : node.getDeclaracoes()) {
            n.accept(this);
        }
        int s = next - antes;
        if(s > 0) e.emit("POP", 0, null, s);
        next = antes;
        return null;
    }

    @Override
    public Void visitReturnDecl(ReturnDecl node) {
        if(node.getExp() != null) node.getExp().accept(this);
        e.emit("RETURN", returnType.getTipo().equalsIgnoreCase("void") ? 0 : 1, null, qtdArgs);
        return null;
    }

    @Override
    public Void visitComandoExp(ComandoExp node) {
        if (node.getValue() != null) {
            empilhou = false;
            node.getValue().accept(this);
            if (empilhou) {
                e.emit("POP", 0, null, 1);
            }
        }
        if (node.getId() != null) {
            empilhou = false;
            node.getId().accept(this);
            if (empilhou) {
                e.emit("POP", 0, null, 1);
            }
        }
        return null;
    }

    @Override
    public Void visitTipo(Tipo node) {
        return null; //TODO: Eh isso aqui msm ne?
    }

    @Override
    public Void visitNoIdentificador(NoIdentificador node) {
        Symbol s = sym(node);

        if(s.isFuncao()) {
            System.out.println("que...\n");
        }

        e.emit("LOAD", 1, reg(s), s.getOffset()); //TODO: E esse offset ?
        return null;
    }

    @Override
    public Void visitParamNo(ParamNo node) {
        return null; // realmente nao faz nada
    }

    @Override
    public Void visitNoInicial(NoInicial node) {
        if(node.getDecls() != null) {
            for(Decl d : node.getDecls()) {
                if(d != null) d.accept(this);
            }
        }

        Symbol mainSym = table.lookup("main");
        if (mainSym == null) {
            throw new RuntimeException("Funcao 'main' não declarada!");
        }
        Label mainLabel = new Label();
        mainLabel.setAddress(mainSym.getOffset());
        e.emitCall("SB", mainLabel);

        e.emit("HALT", 0, null, 0);
        return null;
    }

}
