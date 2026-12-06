package visitor;

import CodeGeneration.Emitter;
import CodeGeneration.Label;
import ast.*;
import symboltable.StackSymbolTable;
import symboltable.Symbol;
import symboltable.SymbolTable;

public class CodeGenVisitor implements Visitor<Void> {

    final Emitter e = new Emitter();
    final SymbolTable table = new StackSymbolTable();
    int level = 0;
    int next = 0;

    String listing(No programa) {
        programa.accept(this);
        e.emit("HALT", 0, null, 0);
        return e.listing();
    }

    private Symbol sym(NoIdentificador i) {
        if(i.getDecl() == null) throw new RuntimeException("Nao declarado: " + i.getName()); // isso aqui nao devia acontecer ne...
        return i.getDecl();
    }

    private String reg(Symbol s) {
        if(s.getLevel() == 0) {
            return "SB";
        }
        int k = level - s.getLevel();
        return k == 0 ? "LB" : "L" + k;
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
        } else {
            System.out.println(node.getType().getTipo() + " Nao implementado!");
        }
        return null;
    }


    @Override
    public Void visitAtribExp(AtribExp node) { //TODO: implementar +=. -= etc
        node.getValue().accept(this);
        Symbol s = sym((NoIdentificador) node.getId()); // teoricamente sempre vai ser NoIdentificador (se nao fosse teria dado erro antes)
        e.emit("STORE", 1, reg(s), s.getOffset());
        return null;
    }

    @Override
    public Void visitChamadaExp(ChamadaExp node) {
        return null;
    }

    @Override
    public Void visitDeclVarGlobal(DeclVarGlobal node) {
        return var(node.getAtrib(), node.getId(), node);
    }

    private Void var(Exp atrib, String id, Decl node) {
        if(atrib != null) {
            atrib.accept(this);
        } else {
            e.emit("PUSH", 0, null, 1);
        }
        Symbol s = table.lookup(id);
        s.setOffset(next++);
        return null;
    }

    @Override
    public Void visitDeclVarLocal(DeclVarLocal node) {
        return var(node.getAtrib(), node.getId(), node);
    }

    @Override
    public Void visitDeclFunc(DeclFunc node) {
        return null;
    }

    @Override
    public Void visitIfDecl(IfDecl node) {
        Label g = e.newLabel();
        Label h = e.newLabel();
        node.getCondicao().accept(this);
        e.emitJump("JUMPIF", 0, g);
        node.getThenDecl().accept(this);
        if(node.getElseDecl() != null) {
            e.emitJump("JUMP", 0, h);
            e.place(g);
            node.getElseDecl().accept(this);
            e.place(h);
        }
        return null;
    }

    @Override
    public Void visitElseDecl(ElseDecl node) {
        return null;
    }

    @Override
    public Void visitWhileDecl(WhileDecl node) {
        Label g = e.newLabel();
        Label h = e.newLabel();
        e.emitJump("JUMP", 0, h);
        e.place(g);
        node.getCorpo().accept(this);
        e.place(h);
        node.getCondicao().accept(this);
        e.emitJump("JUMPIF", 1, g);
        return null;
    }

    @Override
    public Void visitForDecl(ForDecl node) {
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
        table.closeScope();
        return null;
    }

    @Override
    public Void visitReturnDecl(ReturnDecl node) {
        return null;
    }

    @Override
    public Void visitComandoExp(ComandoExp node) {
        return null;
    }

    @Override
    public Void visitTipo(Tipo node) {
        return null;
    }

    @Override
    public Void visitNoIdentificador(NoIdentificador node) {
        Symbol s = table.lookup(node.getName());

        if(s.isFuncao()) {
            System.out.println("que...\n");
        }

        e.emit("LOAD", 1, reg(s), s.getOffset()); //TODO: E esse offset ?
        return null;
    }

    @Override
    public Void visitParamNo(ParamNo node) {
        return null;
    }

    @Override
    public Void visitNoInicial(NoInicial node) {
        return null;
    }


}
