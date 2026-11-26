/* Meus pedidos: lista, detalhe expansível, pagamento e cancelamento. */
(async () => {
    if (!Cliente.exigirLogin()) return;
    Cliente.desenharTopo();

    const $ = (id) => document.getElementById(id);
    const R = CF.rotas;
    let pedidos = [];

    // Avaliações que o cliente já fez
    const avaliacoes = new Map();
    const modalAvaliar = new bootstrap.Modal($('modalAvaliar'));
    let avaliando = null;   // { pedidoId, produtoId | null, nome }
    let notaEscolhida = 0;
    const TEXTO_NOTA = ['Escolha de 1 a 5 estrelas.', 'Muito ruim', 'Ruim', 'Regular', 'Bom', 'Excelente'];

    // Guarda quais pedidos estavam com o detalhe aberto, para não fechar quando a lista é redesenhada
    const abertos = new Set();

    // Um Brick por pedido: guardamos o controlador para poder desmontar antes de abrir de novo
    const bricks = new Map();

    // Pedido recém-criado no carrinho
    const novos = Number(new URLSearchParams(location.search).get('novos'));
    if (novos) {
        $('avisoNovo').textContent = novos === 1 ? 'Pedido criado com sucesso! Clique em "Pagar agora" para finalizar.' : `${novos} pedidos criados, um para cada loja. Pague cada um deles.`;
        $('avisoNovo').classList.remove('d-none');
    }

    // O cliente só pode cancelar antes do envio; a API confirma a regra.
    const podeCancelar = (p) => ['PENDENTE', 'PAGAMENTO_RECUSADO'].includes(p.status);
    // Só pedidos aguardando pagamento (ou com pagamento recusado) mostram o botão de pagar
    const podePagar = (p) => ['PENDENTE', 'PAGAMENTO_RECUSADO'].includes(p.status);

    // ItemPedidoResponse: produtoId, produtoNome, quantidade, precoUnitario, subtotal
    function itemHtml(i, p) {
        // Pedido personalizado: uma linha só, com o valor total combinado no orçamento
        if (p.personalizacao) {
            return `<div class="cli-linha"><span>${CF.esc(p.personalizacao.quantidade)} × ${CF.esc(i.produtoNome)}
          <span class="cf-selo azul ms-1">Personalizado</span></span><span>${CF.brl(i.subtotal)}</span></div>`;
        }
        return `<div class="cli-linha"><span>${CF.esc(i.quantidade)} × ${CF.esc(i.produtoNome)}
      <span class="text-muted small">(${CF.brl(i.precoUnitario)} cada)</span></span><span>${CF.brl(i.subtotal)}</span></div>`;
    }

    // O que foi combinado com o vendedor (só em pedido que nasceu de um orçamento)
    function personalizacaoHtml(p) {
        const z = p.personalizacao;
        if (!z) return '';
        const linha = (r, v) => v ? `<div class="cli-linha"><span class="text-muted">${CF.esc(r)}</span><span class="text-end">${CF.esc(v)}</span></div>` : '';
        return `<h2 class="h6 mt-3">Personalização combinada</h2>
        <div class="mb-2" style="white-space:pre-wrap">${CF.esc(z.descricao)}</div>
        ${linha('Tamanho', z.tamanho)}${linha('Cor', z.cor)}${linha('Material', z.material)}${linha('Acabamento', z.acabamento)}${linha('Observações', z.observacoes)}
        ${linha('Prazo de produção', z.prazoProducaoDias ? `${z.prazoProducaoDias} dia(s)` : '')}`;
    }

    // ---------------------------------------------------------------- Avaliações

    // Um item por produto (o pedido personalizado repete o produto-base) + a loja
    const produtosDoPedido = (p) => [...new Map((p.itens ?? []).map((i) => [i.produtoId, i])).values()];
    const avaliacoesDe = (p) => avaliacoes.get(String(p.id)) ?? [];
    const pendentesDeAvaliacao = (p) =>
        p.status === 'ENTREGUE' ? produtosDoPedido(p).length + 1 - avaliacoesDe(p).length : 0;

    function avaliacaoHtml(p) {
        if (p.status !== 'ENTREGUE') return '';
        const feitas = avaliacoesDe(p);
        const linha = (nome, tipo, feita, atributos) => `<div class="cli-avaliar">
          <div><div class="fw-semibold">${CF.esc(nome)}</div><div class="small text-muted">${tipo}</div></div>
          ${feita
            ? `<div class="text-end">${CF.estrelas(feita.nota)}${feita.comentario ? `<div class="small text-muted" style="white-space:pre-wrap">${CF.esc(feita.comentario)}</div>` : ''}</div>`
            : `<button class="btn btn-sm btn-outline-primary" data-acao="avaliar" ${atributos}><i class="bi bi-star me-1"></i>Avaliar</button>`}
        </div>`;

        const itens = produtosDoPedido(p).map((i) => linha(i.produtoNome, 'Produto',
            feitas.find((a) => a.produtoId === i.produtoId),
            `data-produto="${CF.esc(i.produtoId)}" data-nome="${CF.esc(i.produtoNome)}"`)).join('');
        const loja = linha(p.lojaNome, 'Loja (atendimento, prazo, embalagem)',
            feitas.find((a) => a.produtoId == null), `data-nome="${CF.esc(p.lojaNome)}" data-loja="1"`);
        return `<h2 class="h6 mt-3">Avaliações</h2>${itens}${loja}`;
    }

    function pintarEstrelas() {
        document.querySelectorAll('#avEstrelas [data-nota]').forEach((b) => {
            const marcada = Number(b.dataset.nota) <= notaEscolhida;
            b.querySelector('i').className = `bi ${marcada ? 'bi-star-fill' : 'bi-star'}`;
            b.setAttribute('aria-checked', String(Number(b.dataset.nota) === notaEscolhida));
        });
        $('avNotaTexto').textContent = TEXTO_NOTA[notaEscolhida];
    }

    $('avEstrelas').addEventListener('click', (ev) => {
        const b = ev.target.closest('[data-nota]');
        if (!b) return;
        notaEscolhida = Number(b.dataset.nota);
        pintarEstrelas();
    });

    function abrirAvaliacao(pedidoId, botao) {
        const loja = botao.dataset.loja === '1';
        avaliando = { pedidoId, produtoId: loja ? null : Number(botao.dataset.produto) };
        notaEscolhida = 0;
        $('avComentario').value = '';
        $('avTitulo').textContent = loja ? 'Avaliar a loja' : 'Avaliar o produto';
        $('avAlvo').textContent = botao.dataset.nome;
        pintarEstrelas();
        modalAvaliar.show();
    }

    $('formAvaliar').addEventListener('submit', async (ev) => {
        ev.preventDefault();
        if (!avaliando) return;
        if (!notaEscolhida) return CF.toast('Escolha uma nota de 1 a 5 estrelas.', 'erro');
        const corpo = { nota: notaEscolhida, comentario: $('avComentario').value.trim() };
        if (avaliando.produtoId != null) corpo.produtoId = avaliando.produtoId;
        await CF.comCarregando(ev.submitter, async () => {
            try {
                await CF.api(R.avaliacoesPedido(avaliando.pedidoId), { metodo: 'POST', corpo });
                abertos.add(String(avaliando.pedidoId));
                modalAvaliar.hide();
                CF.toast('Avaliação enviada. Obrigado!');
                await carregar();
            } catch (e) { CF.erro(e); }   // ex.: "Você já avaliou este produto neste pedido."
        });
    });

    // Bloco de pagamento dentro do detalhe do pedido
    function pagamentoHtml(p) {
        const aviso = p.status === 'PAGAMENTO_RECUSADO'
            ? '<p class="small text-danger mt-3 mb-0">O pagamento anterior foi recusado. Você pode tentar novamente com outro cartão.</p>'
            : '';

        if (p.status === 'PAGAMENTO_EM_ANALISE') {
            return '<p class="small text-muted mt-3 mb-0">Pagamento em análise. Assim que o Mercado Pago confirmar, o status do pedido é atualizado.</p>';
        }
        if (!podePagar(p)) return '';
        return `${aviso}
        <button class="btn btn-sm btn-success mt-3 me-2" data-acao="pagar">Pagar agora</button>
        <div id="brick-${CF.esc(p.id)}" class="mt-3"></div>`;
    }

    function pedidoHtml(p) {
        const id = CF.esc(p.id);
        const aberto = abertos.has(String(p.id));
        return `<article class="cf-card cli-pedido" data-id="${id}">
      <div class="cli-pedido-cab">
        <div><div class="fw-bold">Pedido #${id} · ${CF.esc(p.lojaNome)}</div><div class="small text-muted">${Cliente.dataHora(p.dataCriacao)}</div></div>
        <div class="d-flex align-items-center gap-3"><strong>${CF.brl(p.valorTotal)}</strong>${CF.selo(p.status)}${pendentesDeAvaliacao(p) > 0 ? '<span class="cf-selo ambar">Avalie</span>' : ''}
          <button class="btn btn-sm btn-outline-primary" data-acao="detalhe" aria-expanded="${aberto}">${aberto ? 'Ocultar detalhes' : 'Ver detalhes'}</button></div>
      </div>
      <div class="cli-pedido-detalhe ${aberto ? '' : 'd-none'}">
        <h2 class="h6 mt-3">Itens</h2>
        ${(p.itens ?? []).map((i) => itemHtml(i, p)).join('')}
        ${personalizacaoHtml(p)}
        <hr>
        <div class="cli-linha"><span>Produtos</span><span>${CF.brl(p.valorProdutos)}</span></div>
        <div class="cli-linha"><span>Frete (${CF.esc(p.freteServico || '—')}${p.fretePrazoDias ? ` · ${CF.esc(p.fretePrazoDias)} dia(s)` : ''})</span><span>${CF.brl(p.valorFrete)}</span></div>
        <div class="cli-linha fw-bold"><span>Total</span><span>${CF.brl(p.valorTotal)}</span></div>
        <h2 class="h6 mt-3">Entrega</h2>
        <div class="text-muted">${CF.esc(Cliente.enderecoLinha(p.enderecoEntrega))}</div>
        ${p.codigoRastreio ? `<div class="mt-2"><span class="text-muted">Código de rastreio:</span> <strong>${CF.esc(p.codigoRastreio)}</strong></div>` : ''}
        ${avaliacaoHtml(p)}
        ${pagamentoHtml(p)}
        ${podeCancelar(p) ? `<button class="btn btn-sm btn-outline-danger mt-3" data-acao="cancelar">Cancelar pedido</button>` : ''}
      </div>
    </article>`;
    }

    function desenhar() {

        bricks.forEach((b) => { try { b.unmount(); } catch { /* já removido */ } });
        bricks.clear();

        $('listaPedidos').innerHTML = pedidos.length
            ? pedidos.map(pedidoHtml).join('')
            : `<div class="cf-card"><div class="cf-vazio"><i class="bi bi-receipt"></i>Você ainda não fez pedidos.<br>
          <a class="btn btn-primary btn-sm mt-3" href="${CF.url('/')}">Ver produtos</a></div></div>`;
    }

    async function carregar() {
        try {
            pedidos = CF.lista(await CF.api(R.pedidos)).sort((a, b) => String(b.dataCriacao).localeCompare(String(a.dataCriacao)));
        } catch (e) { CF.erro(e); pedidos = []; }
        // O que já foi avaliado nos pedidos entregues (para mostrar as estrelas ou o botão "Avaliar")
        await Promise.all(pedidos.filter((p) => p.status === 'ENTREGUE').map(async (p) => {
            try { avaliacoes.set(String(p.id), CF.lista(await CF.api(R.avaliacoesPedido(p.id)))); }
            catch { avaliacoes.set(String(p.id), []); }
        }));
        desenhar();
    }

    // Pagamento (Checkout Bricks)

    const MENSAGEM_BLOQUEIO = 'Não foi possível carregar o formulário de pagamento. '
        + 'Provavelmente o navegador ou uma extensão está bloqueando o domínio do Mercado Pago (mlstatic.com). '
        + 'Desative o bloqueador de anúncios / a prevenção de rastreamento para este site e tente de novo.';

    function mostrarFalha(alvo, texto) {
        const el = $(alvo);
        if (el) el.innerHTML = `<div class="alert alert-warning small mb-0" role="alert">${CF.esc(texto)}</div>`;
    }

    async function abrirPagamento(pedido) {
        const alvo = `brick-${pedido.id}`;
        const el = $(alvo);
        if (!el) throw new Error('Abra os detalhes do pedido para pagar.');

        if (typeof MercadoPago === 'undefined') {
            mostrarFalha(alvo, MENSAGEM_BLOQUEIO);
            throw new Error('O SDK do Mercado Pago não carregou.');
        }

        // Se o Brick já estava aberto neste pedido, remove antes de criar outro
        if (bricks.has(String(pedido.id))) {
            try { bricks.get(String(pedido.id)).unmount(); } catch { /* ignora */ }
            bricks.delete(String(pedido.id));
        }
        el.innerHTML = '<p class="small text-muted mb-0">Carregando formulário de pagamento...</p>';

        const { publicKey } = await CF.api('/api/pagamentos/config');
        if (!publicKey) throw new Error('A chave pública do Mercado Pago não está configurada no servidor.');

        const mp = new MercadoPago(publicKey, { locale: 'pt-BR' });
        const email = CF.usuario()?.email;

        // Se o formulário não ficar pronto em 12s, quase certamente foi bloqueado pelo navegador
        let pronto = false;
        const vigia = setTimeout(() => { if (!pronto) mostrarFalha(alvo, MENSAGEM_BLOQUEIO); }, 12000);

        try {
            const controlador = await mp.bricks().create('payment', alvo, {
                initialization: {
                    // Só para exibir o total e as parcelas. O valor cobrado é sempre o do servidor.
                    amount: Number(pedido.valorTotal),
                    ...(email ? { payer: { email } } : {}),
                },
                customization: {
                    paymentMethods: {
                        creditCard: 'all',
                        debitCard: 'all',
                        maxInstallments: 6,
                    },
                },
                callbacks: {
                    onReady: () => {
                        pronto = true;
                        clearTimeout(vigia);
                        // Remove a mensagem "Carregando", se o Brick não a tiver substituído
                        el.querySelectorAll(':scope > p.text-muted').forEach((n) => n.remove());
                    },
                    onSubmit: async ({ selectedPaymentMethod, formData }) => {
                        try {
                            const r = await CF.api(`/api/pedidos/${pedido.id}/pagamento`,
                                { metodo: 'POST', corpo: { ...formData, tipo: selectedPaymentMethod } });
                            mostrarResultado(pedido, alvo, r);
                        } catch (e) {
                            CF.erro(e);
                            throw e;      // faz o Brick destravar o botão
                        }
                    },
                    onError: (erro) => {
                        console.error('Erro no Brick de pagamento:', erro);
                        clearTimeout(vigia);
                        if (!pronto) mostrarFalha(alvo, MENSAGEM_BLOQUEIO);
                    },
                },
            });
            bricks.set(String(pedido.id), controlador);
        } catch (e) {
            clearTimeout(vigia);
            console.error('Falha ao criar o Brick:', e);
            mostrarFalha(alvo, MENSAGEM_BLOQUEIO);
            throw e;
        }
    }

    // Mostra o que aconteceu depois que o cliente enviou o pagamento
    function mostrarResultado(pedido, alvo, r) {
        const el = $(alvo);

        if (r.status === 'APROVADO') CF.toast('Pagamento aprovado!');
        else if (r.status === 'RECUSADO') CF.toast('Pagamento recusado. Tente outro cartão.', 'erro');
        else CF.toast('Pagamento em análise. Avisaremos quando for confirmado.');
        carregar();   // redesenha a lista com o status novo
    }

    //  Cliques na lista

    $('listaPedidos').addEventListener('click', async (ev) => {
        const botao = ev.target.closest('[data-acao]');
        if (!botao) return;
        const cartao = botao.closest('.cli-pedido');
        if (!cartao) return;
        const idPedido = cartao.dataset.id;
        const pedido = pedidos.find((x) => String(x.id) === idPedido);

        if (botao.dataset.acao === 'detalhe') {
            const detalhe = cartao.querySelector('.cli-pedido-detalhe');
            const abrir = detalhe.classList.toggle('d-none') === false;
            botao.textContent = abrir ? 'Ocultar detalhes' : 'Ver detalhes';
            botao.setAttribute('aria-expanded', abrir);
            if (abrir) abertos.add(idPedido); else abertos.delete(idPedido);
            return;
        }

        if (botao.dataset.acao === 'avaliar') {
            abrirAvaliacao(Number(idPedido), botao);
            return;
        }

        if (botao.dataset.acao === 'pagar') {
            if (!pedido) return;
            abertos.add(idPedido);
            botao.disabled = true;
            try { await abrirPagamento(pedido); }
            catch (e) { CF.erro(e); }
            finally { botao.disabled = false; }
            return;
        }

        if (botao.dataset.acao === 'cancelar') {
            const aviso = pedido?.personalizacao ? 'Cancelar este pedido personalizado?' : 'Cancelar este pedido? O estoque dos itens será devolvido.';
            if (!confirm(aviso)) return;
            await CF.comCarregando(botao, async () => {
                try { await CF.api(R.pedidoCancelar(idPedido), { metodo: 'POST' }); CF.toast('Pedido cancelado.'); await carregar(); }
                catch (e) { CF.erro(e); }
            });
        }
    });

    await carregar();
})();
