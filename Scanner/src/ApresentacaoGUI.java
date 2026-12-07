import CodeGeneration.TamInterpreter;
import Scanner.LexScanner;
import ast.NoInicial;
import parserLL1.ParserLL1;
import visitor.CodeGenVisitor;
import visitor.SymbolTableVisitor;
import visitor.TreePrinterVisitor;
import visitor.TypeCheckerVisitor;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.border.MatteBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.BadLocationException;
import javax.swing.text.Style;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

public class ApresentacaoGUI extends JFrame {

    private enum Status {
        PENDENTE("Pendente", new Color(130, 138, 148)),
        SUCESSO("Executado", new Color(34, 139, 87)),
        BLOQUEADO("Erros capturados", new Color(204, 102, 20)),
        FALHA("Falha na execução", new Color(185, 45, 45));

        final String rotulo;
        final Color cor;

        Status(String rotulo, Color cor) {
            this.rotulo = rotulo;
            this.cor = cor;
        }
    }

    private record ResultadoCompilacao(
            Status status,
            boolean erroParser,
            int errosSimbolos,
            int errosTipos,
            int avisosTipos,
            String logEtapas,
            String astTexto,
            String codigoTam,
            String saidaExecucao,
            String resumoExecucao,
            String relatorioCompleto
    ) {}

    private static final class ItemTeste {
        final Path arquivo;
        final String codigoOriginal;
        String codigoAtual;
        boolean marcado = true;
        ResultadoCompilacao ultimoResultado;

        ItemTeste(Path arquivo, String codigoOriginal) {
            this.arquivo = arquivo;
            this.codigoOriginal = codigoOriginal;
            this.codigoAtual = codigoOriginal;
        }

        String nome() {
            return arquivo.getFileName().toString();
        }

        boolean modificado() {
            return !codigoAtual.equals(codigoOriginal);
        }

        Status status() {
            return ultimoResultado == null ? Status.PENDENTE : ultimoResultado.status();
        }
    }

    private static final Font FONTE_MONO = new Font(Font.MONOSPACED, Font.PLAIN, 13);
    private static final Font FONTE_UI = new Font(Font.SANS_SERIF, Font.PLAIN, 13);
    private static final Font FONTE_UI_BOLD = new Font(Font.SANS_SERIF, Font.BOLD, 13);

    private final Path raizTestes = resolverRaizTestes();
    private final DefaultListModel<ItemTeste> modeloLista = new DefaultListModel<>();
    private final JList<ItemTeste> listaTestes = new JList<>(modeloLista);

    private final JComboBox<String> seletorPasta = new JComboBox<>(new String[]{
            "Apresentação (test/apresentacao)",
            "Suíte de Tipos (test/programas)"
    });
    private final JLabel tituloArquivo = new JLabel("Nenhum arquivo selecionado");
    private final JTextArea areaCodigo = new JTextArea();
    private final JTextArea numeracaoLinhas = new JTextArea("1");
    private final JTextField campoEntrada = new JTextField();

    private final JLabel badgeSintatico = criarBadge("Léxico / Sintático: —", new Color(110, 118, 129));
    private final JLabel badgeSimbolos = criarBadge("Símbolos: —", new Color(110, 118, 129));
    private final JLabel badgeTipos = criarBadge("Tipos: —", new Color(110, 118, 129));
    private final JLabel badgeTam = criarBadge("TAM: —", new Color(110, 118, 129));

    private final JTextPane painelEtapas = new JTextPane();
    private final JTextArea areaTam = criarAreaSaida();
    private final JTextArea areaExecucao = criarAreaSaida();
    private final JLabel infoExecucao = new JLabel(" ");
    private final JTextArea areaAst = criarAreaSaida();
    private final JTextPane painelLote = new JTextPane();
    private final JTabbedPane abasDireita = new JTabbedPane();

    private final JButton botaoRodarAtual = new JButton("Rodar Atual");
    private final JButton botaoRodarMarcados = new JButton("Rodar Marcados");
    private final JButton botaoRestaurar = new JButton("Restaurar Original");

    private boolean atualizandoEditor;

    public ApresentacaoGUI() {
        super("Compilador — Painel de Apresentação e Testes");
        setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        setSize(1360, 820);
        setMinimumSize(new Dimension(1020, 640));
        setLocationRelativeTo(null);

        painelEtapas.setEditable(false);
        painelEtapas.setFont(FONTE_MONO);
        painelLote.setEditable(false);
        painelLote.setFont(FONTE_MONO);

        JSplitPane divisaoPrincipal = new JSplitPane(
                JSplitPane.HORIZONTAL_SPLIT,
                construirPainelEsquerdo(),
                construirPainelDireito()
        );
        divisaoPrincipal.setDividerLocation(300);
        divisaoPrincipal.setBorder(new EmptyBorder(8, 8, 8, 8));
        setContentPane(divisaoPrincipal);

        configurarEventos();
        carregarDiretorio("apresentacao");
    }

    private JComponent construirPainelEsquerdo() {
        JPanel painel = new JPanel(new BorderLayout(0, 8));
        painel.setBorder(new EmptyBorder(0, 0, 0, 4));

        seletorPasta.setFont(FONTE_UI);
        painel.add(seletorPasta, BorderLayout.NORTH);

        listaTestes.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        listaTestes.setCellRenderer(new RenderizadorItem());
        listaTestes.setFixedCellHeight(30);
        painel.add(new JScrollPane(listaTestes), BorderLayout.CENTER);

        JPanel botoesSelecao = new JPanel(new GridLayout(1, 2, 6, 0));
        JButton btnTodos = new JButton("Marcar todos");
        JButton btnNenhum = new JButton("Desmarcar");
        btnTodos.setFont(FONTE_UI);
        btnNenhum.setFont(FONTE_UI);
        btnTodos.addActionListener(e -> definirMarcacaoTodos(true));
        btnNenhum.addActionListener(e -> definirMarcacaoTodos(false));
        botoesSelecao.add(btnTodos);
        botoesSelecao.add(btnNenhum);

        botaoRodarMarcados.setFont(FONTE_UI_BOLD);

        JPanel rodape = new JPanel(new BorderLayout(0, 6));
        rodape.add(botoesSelecao, BorderLayout.NORTH);
        rodape.add(botaoRodarMarcados, BorderLayout.SOUTH);
        painel.add(rodape, BorderLayout.SOUTH);

        return painel;
    }

    private JComponent construirPainelDireito() {
        JSplitPane divisao = new JSplitPane(
                JSplitPane.HORIZONTAL_SPLIT,
                construirPainelEditor(),
                construirPainelSaidas()
        );
        divisao.setDividerLocation(430);
        divisao.setResizeWeight(0.42);
        divisao.setBorder(null);
        return divisao;
    }

    private JComponent construirPainelEditor() {
        JPanel painel = new JPanel(new BorderLayout(0, 6));
        painel.setBorder(new EmptyBorder(0, 4, 0, 4));

        JPanel cabecalho = new JPanel(new BorderLayout(6, 0));
        tituloArquivo.setFont(FONTE_UI_BOLD);
        cabecalho.add(tituloArquivo, BorderLayout.CENTER);

        JPanel acoes = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        botaoRestaurar.setFont(FONTE_UI);
        botaoRestaurar.setEnabled(false);
        botaoRodarAtual.setFont(FONTE_UI_BOLD);
        acoes.add(botaoRestaurar);
        acoes.add(botaoRodarAtual);
        cabecalho.add(acoes, BorderLayout.EAST);
        painel.add(cabecalho, BorderLayout.NORTH);

        areaCodigo.setFont(FONTE_MONO);
        areaCodigo.setTabSize(2);
        areaCodigo.setMargin(new Insets(6, 8, 6, 8));

        numeracaoLinhas.setEditable(false);
        numeracaoLinhas.setFocusable(false);
        numeracaoLinhas.setFont(FONTE_MONO);
        boolean editorEscuro = fundoEscuro(areaCodigo.getBackground());
        numeracaoLinhas.setBackground(editorEscuro ? new Color(38, 42, 48) : new Color(242, 244, 247));
        numeracaoLinhas.setForeground(editorEscuro ? new Color(145, 152, 161) : new Color(120, 128, 138));
        numeracaoLinhas.setBorder(BorderFactory.createCompoundBorder(
                new MatteBorder(0, 0, 0, 1, editorEscuro ? new Color(68, 74, 84) : new Color(218, 222, 228)),
                new EmptyBorder(6, 8, 6, 8)
        ));

        JScrollPane scrollCodigo = new JScrollPane(areaCodigo);
        scrollCodigo.setRowHeaderView(numeracaoLinhas);
        painel.add(scrollCodigo, BorderLayout.CENTER);

        JPanel painelStdin = new JPanel(new BorderLayout(6, 0));
        JLabel rotuloStdin = new JLabel("Entrada (read):");
        rotuloStdin.setFont(FONTE_UI);
        campoEntrada.setFont(FONTE_MONO);
        campoEntrada.setToolTipText("Valores inteiros separados por espaço ou linha para chamadas read()");
        painelStdin.add(rotuloStdin, BorderLayout.WEST);
        painelStdin.add(campoEntrada, BorderLayout.CENTER);
        painel.add(painelStdin, BorderLayout.SOUTH);

        return painel;
    }

    private JComponent construirPainelSaidas() {
        JPanel painel = new JPanel(new BorderLayout(0, 6));
        painel.setBorder(new EmptyBorder(0, 4, 0, 0));

        JPanel barraBadges = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        barraBadges.add(badgeSintatico);
        barraBadges.add(badgeSimbolos);
        barraBadges.add(badgeTipos);
        barraBadges.add(badgeTam);
        painel.add(barraBadges, BorderLayout.NORTH);

        JPanel blocoEtapas = envolverComTitulo("Saída das Etapas (Léxico, Sintático, Símbolos e Tipos)", new JScrollPane(painelEtapas));
        JPanel blocoTam = envolverComTitulo("Código TAM Gerado", new JScrollPane(areaTam));

        JPanel blocoExec = envolverComTitulo("Saída da Execução (TamInterpreter)", new JScrollPane(areaExecucao));
        infoExecucao.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        infoExecucao.setBorder(new EmptyBorder(3, 2, 0, 2));
        blocoExec.add(infoExecucao, BorderLayout.SOUTH);

        JSplitPane divisaoInferior = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, blocoTam, blocoExec);
        divisaoInferior.setResizeWeight(0.55);
        divisaoInferior.setDividerLocation(310);
        divisaoInferior.setBorder(null);

        JSplitPane divisaoPipeline = new JSplitPane(JSplitPane.VERTICAL_SPLIT, blocoEtapas, divisaoInferior);
        divisaoPipeline.setResizeWeight(0.45);
        divisaoPipeline.setDividerLocation(290);
        divisaoPipeline.setBorder(null);

        abasDireita.setFont(FONTE_UI);
        abasDireita.addTab("Pipeline & TAM", divisaoPipeline);
        abasDireita.addTab("Árvore Sintática (AST)", new JScrollPane(areaAst));
        abasDireita.addTab("Console do Lote", new JScrollPane(painelLote));

        painel.add(abasDireita, BorderLayout.CENTER);
        return painel;
    }

    private void configurarEventos() {
        seletorPasta.addActionListener(e -> carregarDiretorio(seletorPasta.getSelectedIndex() == 0 ? "apresentacao" : "programas"));

        listaTestes.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                int idx = listaTestes.locationToIndex(e.getPoint());
                if (idx < 0) return;
                Rectangle celula = listaTestes.getCellBounds(idx, idx);
                if (celula != null && e.getX() - celula.x <= 28) {
                    ItemTeste item = modeloLista.get(idx);
                    item.marcado = !item.marcado;
                    listaTestes.repaint(celula);
                } else if (e.getClickCount() == 2) {
                    executarAtual();
                }
            }
        });

        listaTestes.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) exibirItemSelecionado();
        });

        areaCodigo.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) { aoEditarCodigo(); }
            @Override
            public void removeUpdate(DocumentEvent e) { aoEditarCodigo(); }
            @Override
            public void changedUpdate(DocumentEvent e) { aoEditarCodigo(); }
        });

        botaoRestaurar.addActionListener(e -> {
            ItemTeste item = listaTestes.getSelectedValue();
            if (item == null) return;
            item.codigoAtual = item.codigoOriginal;
            exibirItemSelecionado();
        });

        botaoRodarAtual.addActionListener(e -> executarAtual());
        botaoRodarMarcados.addActionListener(e -> executarMarcados());
    }

    private void aoEditarCodigo() {
        atualizarNumeracaoLinhas();
        if (atualizandoEditor) return;
        ItemTeste item = listaTestes.getSelectedValue();
        if (item != null) {
            item.codigoAtual = areaCodigo.getText();
            atualizarCabecalhoEditor(item);
            listaTestes.repaint();
        }
    }

    private void atualizarNumeracaoLinhas() {
        int linhas = Math.max(1, areaCodigo.getLineCount());
        StringBuilder sb = new StringBuilder(linhas * 4);
        for (int i = 1; i <= linhas; i++) {
            if (i > 1) sb.append('\n');
            sb.append(i);
        }
        numeracaoLinhas.setText(sb.toString());
    }

    private void carregarDiretorio(String subpasta) {
        modeloLista.clear();
        Path dir = raizTestes.resolve(subpasta);
        if (Files.isDirectory(dir)) {
            try (Stream<Path> arquivos = Files.list(dir)) {
                arquivos.filter(p -> p.toString().endsWith(".txt"))
                        .sorted(Comparator.comparing(p -> p.getFileName().toString()))
                        .forEach(p -> {
                            try {
                                String conteudo = Files.readString(p, StandardCharsets.UTF_8).replace("\r\n", "\n");
                                modeloLista.addElement(new ItemTeste(p, conteudo));
                            } catch (IOException ignored) {
                            }
                        });
            } catch (IOException ignored) {
            }
        }
        if (!modeloLista.isEmpty()) {
            listaTestes.setSelectedIndex(0);
        } else {
            limparVisualizacao();
        }
    }

    private void definirMarcacaoTodos(boolean valor) {
        for (int i = 0; i < modeloLista.size(); i++) {
            modeloLista.get(i).marcado = valor;
        }
        listaTestes.repaint();
    }

    private void exibirItemSelecionado() {
        ItemTeste item = listaTestes.getSelectedValue();
        if (item == null) {
            limparVisualizacao();
            return;
        }
        atualizandoEditor = true;
        areaCodigo.setText(item.codigoAtual);
        areaCodigo.setCaretPosition(0);
        atualizandoEditor = false;
        atualizarNumeracaoLinhas();
        atualizarCabecalhoEditor(item);

        if (item.ultimoResultado != null) {
            aplicarResultadoNaTela(item.ultimoResultado);
        } else {
            preencherTextoColorido(painelEtapas, "Clique em \"Rodar Atual\" ou \"Rodar Marcados\" para compilar.");
            areaTam.setText("");
            areaExecucao.setText("");
            areaAst.setText("");
            infoExecucao.setText(" ");
            resetarBadges();
        }
    }

    private void atualizarCabecalhoEditor(ItemTeste item) {
        tituloArquivo.setText(item.nome() + (item.modificado() ? "  [editado em memória]" : ""));
        botaoRestaurar.setEnabled(item.modificado());
    }

    private void limparVisualizacao() {
        atualizandoEditor = true;
        areaCodigo.setText("");
        atualizandoEditor = false;
        atualizarNumeracaoLinhas();
        tituloArquivo.setText("Nenhum arquivo encontrado");
        botaoRestaurar.setEnabled(false);
        preencherTextoColorido(painelEtapas, "");
        areaTam.setText("");
        areaExecucao.setText("");
        areaAst.setText("");
        infoExecucao.setText(" ");
        resetarBadges();
    }

    private void resetarBadges() {
        atualizarBadge(badgeSintatico, "Léxico / Sintático: —", new Color(110, 118, 129));
        atualizarBadge(badgeSimbolos, "Símbolos: —", new Color(110, 118, 129));
        atualizarBadge(badgeTipos, "Tipos: —", new Color(110, 118, 129));
        atualizarBadge(badgeTam, "TAM: —", new Color(110, 118, 129));
    }

    private void executarAtual() {
        ItemTeste item = listaTestes.getSelectedValue();
        String codigo = areaCodigo.getText();
        String nome = item != null ? item.nome() : "codigo_avulso.txt";
        String entrada = campoEntrada.getText();

        definirBotoesAtivos(false);
        SwingWorker<ResultadoCompilacao, Void> worker = new SwingWorker<>() {
            @Override
            protected ResultadoCompilacao doInBackground() {
                return compilarEExecutar(nome, codigo, entrada);
            }

            @Override
            protected void done() {
                try {
                    ResultadoCompilacao res = get();
                    if (item != null) {
                        item.ultimoResultado = res;
                        listaTestes.repaint();
                    }
                    aplicarResultadoNaTela(res);
                    if (abasDireita.getSelectedIndex() == 2) {
                        abasDireita.setSelectedIndex(0);
                    }
                } catch (Exception ex) {
                    preencherTextoColorido(painelEtapas, "Falha inesperada: " + ex.getMessage());
                } finally {
                    definirBotoesAtivos(true);
                }
            }
        };
        worker.execute();
    }

    private void executarMarcados() {
        List<ItemTeste> selecionados = new ArrayList<>();
        for (int i = 0; i < modeloLista.size(); i++) {
            ItemTeste it = modeloLista.get(i);
            if (it.marcado) selecionados.add(it);
        }
        if (selecionados.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Marque ao menos um programa na lista à esquerda.",
                    "Nenhum teste marcado", JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        String entrada = campoEntrada.getText();
        definirBotoesAtivos(false);

        SwingWorker<String, Void> worker = new SwingWorker<>() {
            @Override
            protected String doInBackground() {
                StringBuilder lote = new StringBuilder();
                int executadosOk = 0;
                int bloqueados = 0;
                int falhas = 0;

                for (ItemTeste item : selecionados) {
                    ResultadoCompilacao r = compilarEExecutar(item.nome(), item.codigoAtual, entrada);
                    item.ultimoResultado = r;
                    switch (r.status()) {
                        case SUCESSO -> executadosOk++;
                        case BLOQUEADO -> bloqueados++;
                        default -> falhas++;
                    }
                    lote.append(r.relatorioCompleto()).append("\n");
                }

                String cabecalho = String.format(
                        "Resumo do lote (%d programa(s)): %d executado(s) no TAM | %d interrompido(s) por erros | %d falha(s) em execução%n%s%n%n",
                        selecionados.size(), executadosOk, bloqueados, falhas, "=".repeat(86)
                );
                return cabecalho + lote;
            }

            @Override
            protected void done() {
                try {
                    String textoLote = get();
                    preencherTextoColorido(painelLote, textoLote);
                    listaTestes.repaint();
                    ItemTeste atual = listaTestes.getSelectedValue();
                    if (atual != null && atual.ultimoResultado != null) {
                        aplicarResultadoNaTela(atual.ultimoResultado);
                    }
                    abasDireita.setSelectedIndex(selecionados.size() > 1 ? 2 : 0);
                } catch (Exception ex) {
                    preencherTextoColorido(painelLote, "Falha ao executar lote: " + ex.getMessage());
                } finally {
                    definirBotoesAtivos(true);
                }
            }
        };
        worker.execute();
    }

    private void definirBotoesAtivos(boolean ativo) {
        botaoRodarAtual.setEnabled(ativo);
        botaoRodarMarcados.setEnabled(ativo);
        seletorPasta.setEnabled(ativo);
    }

    private void aplicarResultadoNaTela(ResultadoCompilacao r) {
        Color verde = new Color(34, 139, 87);
        Color vermelho = new Color(185, 45, 45);
        Color laranja = new Color(204, 102, 20);
        Color cinza = new Color(110, 118, 129);

        atualizarBadge(badgeSintatico,
                r.erroParser() ? "Léxico / Sintático: ERRO" : "Léxico / Sintático: OK",
                r.erroParser() ? vermelho : verde);

        atualizarBadge(badgeSimbolos,
                r.errosSimbolos() == 0 ? "Símbolos: OK" : "Símbolos: " + r.errosSimbolos() + " erro(s)",
                r.errosSimbolos() == 0 ? verde : vermelho);

        String txtTipos = r.errosTipos() == 0
                ? (r.avisosTipos() == 0 ? "Tipos: OK" : "Tipos: OK (" + r.avisosTipos() + " aviso(s))")
                : "Tipos: " + r.errosTipos() + " erro(s)";
        Color corTipos = r.errosTipos() > 0 ? vermelho : (r.avisosTipos() > 0 ? laranja : verde);
        atualizarBadge(badgeTipos, txtTipos, corTipos);

        if (r.status() == Status.SUCESSO) {
            atualizarBadge(badgeTam, "TAM: Executado", verde);
        } else if (r.status() == Status.BLOQUEADO) {
            atualizarBadge(badgeTam, "TAM: Bloqueado", cinza);
        } else {
            atualizarBadge(badgeTam, "TAM: Falha", vermelho);
        }

        preencherTextoColorido(painelEtapas, r.logEtapas());
        areaAst.setText(r.astTexto());
        areaAst.setCaretPosition(0);
        areaTam.setText(r.codigoTam());
        areaTam.setCaretPosition(0);
        areaExecucao.setText(r.saidaExecucao());
        areaExecucao.setCaretPosition(0);
        infoExecucao.setText(r.resumoExecucao());
    }

    private static synchronized ResultadoCompilacao compilarEExecutar(String nome, String codigo, String entrada) {
        ByteArrayOutputStream bufferEtapas = new ByteArrayOutputStream();
        PrintStream outOriginal = System.out;

        boolean erroParser = false;
        int errosSimbolos = 0;
        int errosTipos = 0;
        int avisosTipos = 0;
        String astTexto = "";
        String codigoTam = "";
        String saidaExecucao = "";
        String resumoExecucao = " ";
        Status status;

        StringBuilder relatorio = new StringBuilder();
        relatorio.append("=== ").append(nome).append(" ===\n");

        System.setOut(new PrintStream(bufferEtapas, true, StandardCharsets.UTF_8));
        try {
            ParserLL1 parser = new ParserLL1(new LexScanner(codigo));
            NoInicial root = parser.parse$();
            erroParser = parser.houveErro();

            if (root == null) {
                System.out.println("Compilação interrompida.");
                status = Status.BLOQUEADO;
                codigoTam = "(árvore sintática nula — código TAM não gerado)";
                saidaExecucao = "(execução não realizada)";
            } else {
                TreePrinterVisitor tpv = new TreePrinterVisitor();
                root.accept(tpv);
                astTexto = tpv.getResult();

                SymbolTableVisitor stv = new SymbolTableVisitor();
                root.accept(stv);
                stv.printErrors();
                errosSimbolos = stv.getErros().size();

                TypeCheckerVisitor tcv = new TypeCheckerVisitor();
                root.accept(tcv);
                tcv.printMensagens();
                errosTipos = tcv.getErros().size();
                avisosTipos = tcv.getAvisos().size();

                if (erroParser || errosSimbolos > 0 || errosTipos > 0) {
                    System.out.println("Compilação interrompida: o gerador de código não será executado.");
                    status = Status.BLOQUEADO;
                    codigoTam = "(bloqueado devido a erros na compilação)";
                    saidaExecucao = "(execução não realizada)";
                    resumoExecucao = "Geração de código impedida por erros.";
                } else {
                    try {
                        CodeGenVisitor cgv = new CodeGenVisitor();
                        root.accept(cgv);
                        codigoTam = cgv.listing();

                        TamInterpreter ti = new TamInterpreter();
                        TamInterpreter.Result res = ti.run(codigoTam, false, 100_000, entrada == null ? "" : entrada);
                        saidaExecucao = res.output().isEmpty() ? "(sem saída em print)" : res.output();
                        resumoExecucao = String.format("Passos executados: %d  |  Topo máx. da pilha: %d",
                                res.steps(), res.maxStack());
                        status = Status.SUCESSO;
                    } catch (Throwable ex) {
                        status = Status.FALHA;
                        if (codigoTam.isEmpty()) {
                            codigoTam = "(falha durante geração de código: " + ex.getMessage() + ")";
                        }
                        saidaExecucao = "Erro em tempo de geração/execução:\n" + ex.getMessage();
                        resumoExecucao = "Falha na etapa de código/TAM.";
                    }
                }
            }
        } catch (Throwable ex) {
            status = Status.FALHA;
            System.out.println("Exceção inesperada: " + ex);
            saidaExecucao = "Exceção: " + ex.getMessage();
        } finally {
            System.setOut(outOriginal);
        }

        String logEtapas = bufferEtapas.toString(StandardCharsets.UTF_8).replace("\r\n", "\n").stripTrailing();
        relatorio.append(logEtapas).append("\n");
        if (status == Status.SUCESSO) {
            relatorio.append("Código TAM:\n").append(codigoTam).append("\nComeçando execução...\n").append(saidaExecucao);
            if (!saidaExecucao.endsWith("\n")) relatorio.append("\n");
        }

        return new ResultadoCompilacao(
                status, erroParser, errosSimbolos, errosTipos, avisosTipos,
                logEtapas, astTexto, codigoTam, saidaExecucao, resumoExecucao, relatorio.toString()
        );
    }

    private static void preencherTextoColorido(JTextPane pane, String texto) {
        StyledDocument doc = pane.getStyledDocument();
        try {
            doc.remove(0, doc.getLength());
        } catch (BadLocationException ignored) {
        }

        boolean escuro = fundoEscuro(pane.getBackground());
        Color corNormal = pane.getForeground() != null ? pane.getForeground()
                : (escuro ? new Color(225, 230, 235) : new Color(36, 41, 47));
        Style normal = criarEstilo(pane, "normal", corNormal, false);
        Style erro = criarEstilo(pane, "erro", escuro ? new Color(255, 110, 110) : new Color(185, 35, 35), true);
        Style aviso = criarEstilo(pane, "aviso", escuro ? new Color(245, 180, 75) : new Color(180, 105, 10), true);
        Style sucesso = criarEstilo(pane, "sucesso", escuro ? new Color(95, 215, 130) : new Color(26, 127, 55), true);
        Style titulo = criarEstilo(pane, "titulo", escuro ? new Color(115, 175, 255) : new Color(25, 85, 175), true);

        String[] linhas = texto.split("\n", -1);
        for (int i = 0; i < linhas.length; i++) {
            String l = linhas[i];
            Style estilo = normal;
            if (l.startsWith("=== ") || l.startsWith("Resumo do lote")) {
                estilo = titulo;
            } else if (l.startsWith("Erro") || l.startsWith("Esperado:") || l.startsWith("Encontrado:")
                    || l.startsWith("Compilação interrompida") || l.startsWith("Exceção")) {
                estilo = erro;
            } else if (l.contains(": aviso:")) {
                estilo = aviso;
            } else if (l.endsWith("sem erros") || l.equals("Parsing terminado!")) {
                estilo = sucesso;
            }
            try {
                doc.insertString(doc.getLength(), i < linhas.length - 1 ? l + "\n" : l, estilo);
            } catch (BadLocationException ignored) {
            }
        }
        pane.setCaretPosition(0);
    }

    private static boolean fundoEscuro(Color c) {
        if (c == null) return false;
        double lum = 0.299 * c.getRed() + 0.587 * c.getGreen() + 0.114 * c.getBlue();
        return lum < 128;
    }

    private static Style criarEstilo(JTextPane pane, String nome, Color cor, boolean negrito) {
        Style s = pane.getStyle(nome);
        if (s == null) s = pane.addStyle(nome, null);
        StyleConstants.setForeground(s, cor);
        StyleConstants.setBold(s, negrito);
        StyleConstants.setFontFamily(s, Font.MONOSPACED);
        StyleConstants.setFontSize(s, 13);
        return s;
    }

    private static JLabel criarBadge(String texto, Color fundo) {
        JLabel l = new JLabel(texto);
        l.setOpaque(true);
        l.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        l.setForeground(Color.WHITE);
        l.setBackground(fundo);
        l.setBorder(new EmptyBorder(4, 9, 4, 9));
        return l;
    }

    private static void atualizarBadge(JLabel badge, String texto, Color fundo) {
        badge.setText(texto);
        badge.setBackground(fundo);
    }

    private static JTextArea criarAreaSaida() {
        JTextArea area = new JTextArea();
        area.setEditable(false);
        area.setFont(FONTE_MONO);
        area.setMargin(new Insets(6, 8, 6, 8));
        return area;
    }

    private static JPanel envolverComTitulo(String titulo, JComponent conteudo) {
        JPanel p = new JPanel(new BorderLayout(0, 4));
        JLabel l = new JLabel(titulo);
        l.setFont(FONTE_UI_BOLD);
        l.setBorder(new EmptyBorder(2, 2, 2, 2));
        p.add(l, BorderLayout.NORTH);
        p.add(conteudo, BorderLayout.CENTER);
        return p;
    }

    private static Path resolverRaizTestes() {
        List<Path> inicios = new ArrayList<>();
        inicios.add(Paths.get("").toAbsolutePath());
        try {
            inicios.add(Paths.get(ApresentacaoGUI.class.getProtectionDomain().getCodeSource().getLocation().toURI()));
        } catch (Exception ignored) {
        }
        for (Path inicio : inicios) {
            for (Path base = inicio; base != null; base = base.getParent()) {
                for (String rel : new String[]{"src/test", "test", "Scanner/src/test"}) {
                    Path t = base.resolve(rel);
                    if (Files.isDirectory(t.resolve("apresentacao")) || Files.isDirectory(t.resolve("programas"))) {
                        return t;
                    }
                }
            }
        }
        return Paths.get("test").toAbsolutePath();
    }

    private static final class RenderizadorItem extends JPanel implements ListCellRenderer<ItemTeste> {
        private final JCheckBox check = new JCheckBox();
        private final JLabel nome = new JLabel();
        private final JLabel status = new JLabel();

        RenderizadorItem() {
            setLayout(new BorderLayout(6, 0));
            setBorder(new EmptyBorder(2, 6, 2, 8));
            check.setOpaque(false);
            nome.setFont(FONTE_UI);
            status.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 11));
            add(check, BorderLayout.WEST);
            add(nome, BorderLayout.CENTER);
            add(status, BorderLayout.EAST);
        }

        @Override
        public Component getListCellRendererComponent(
                JList<? extends ItemTeste> list, ItemTeste value, int index, boolean isSelected, boolean cellHasFocus) {
            check.setSelected(value.marcado);
            nome.setText(value.nome() + (value.modificado() ? " *" : ""));
            status.setText(value.status().rotulo);
            status.setForeground(isSelected ? Color.WHITE : value.status().cor);

            if (isSelected) {
                setBackground(list.getSelectionBackground());
                nome.setForeground(list.getSelectionForeground());
            } else {
                setBackground(list.getBackground());
                nome.setForeground(list.getForeground());
            }
            return this;
        }
    }

    public static void main(String[] args) {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {
        }
        SwingUtilities.invokeLater(() -> new ApresentacaoGUI().setVisible(true));
    }
}
