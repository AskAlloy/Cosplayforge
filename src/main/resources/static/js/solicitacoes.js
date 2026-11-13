/* Personalizados (cliente): lista as solicitações, mostra o orçamento do vendedor e permite aceitar (vira pedido) ou recusar. */
(async () => {
    if (!Cliente.exigirLogin()) return;
    Cliente.desenharTopo();

    const $ = (id) => document.getElementById(id);
    const R = CF.rotas;
    const modalAceite = new bootstrap.Modal($('modalAceite'));

    let solicitacoes = [];
    let enderecos = [];
    const abertos = new Set();          // cartões com os detalhes visíveis
    let primeiraCarga = true;
    // Estado do modal de aceite
    const aceite = { s: null, opcoes: [], escolha: null, carregando: false, erro: '', versao: 0 };

    // ---------- Lista ----------
    const linha = (rotulo, valor) => valor
        ? `<div class="cli-linha"><span class="text-muted">${CF.esc(rotulo)}</span><span class="text-end">${CF.esc(valor)}</span></div>` : '';

    function orcamentoHtml(s) {
        const o = s.orcamento;
        if (!o) return '';
        return `<div class="cli-orcamento">
          <div class="fw-bold mb-2"><i class="bi bi-receipt-cutoff me-1"></i>Orçamento do vendedor</div>
          <div class="cli-linha"><span>Valor${s.quantidade > 1 ? ` (${CF.esc(s.quantidade)} unidades)` : ''}</span><strong>${CF.brl(o.valor)}</strong></div>
          <div class="cli-linha"><span>Prazo de produção</span><span>${CF.esc(o.prazoDias)} dia(s)</span></div>
          ${o.descricao ? `<div class="mt-2 small" style="white-space:pre-wrap">${CF.esc(o.descricao)}</div>` : ''}
          <div class="small text-muted mt-2">O frete é calculado quando você aceita, conforme o endereço de entrega.</div>
        </div>`;
    }

    function acoesHtml(s) {
        switch (s.status) {
            case 'ORCAMENTO_ENVIADO':
                return `<div class="d-flex flex-wrap gap-2 mt-3">
                  <button class="btn btn-primary" data-acao="aceitar"><i class="bi bi-check2-circle me-1"></i>Aceitar orçamento</button>
                  <button class="btn btn-outline-danger" data-acao="recusar">Recusar</button></div>`;
            case 'ORCAMENTO_ACEITO':
                return `<div class="alert alert-success mt-3 mb-0 small">Orçamento aceito${s.pedidoId ? ` — pedido #${CF.esc(s.pedidoId)} criado.` : '.'}
                  <a href="${CF.url('/pedidos')}" class="alert-link">Ver meus pedidos</a></div>`;
            case 'ORCAMENTO_RECUSADO':
                return '<div class="alert alert-secondary mt-3 mb-0 small">Você recusou este orçamento. O vendedor pode enviar uma nova proposta.</div>';
            case 'RECUSADA':
                return `<div class="alert alert-danger mt-3 mb-0 small">O vendedor não pôde atender esta solicitação.${s.motivoRecusa ? `<br><strong>Motivo:</strong> ${CF.esc(s.motivoRecusa)}` : ''}</div>`;
            default:
                return '<div class="alert alert-info mt-3 mb-0 small">Aguardando o vendedor responder com um orçamento.</div>';
        }
    }

    function solicitacaoHtml(s) {
        const id = CF.esc(s.id);
        const aberto = abertos.has(s.id);
        return `<article class="cf-card cli-pedido" data-id="${id}">
      <div class="cli-pedido-cab">
        <div><div class="fw-bold">${CF.esc(s.produtoNome)} · ${CF.esc(s.lojaNome)}</div>
          <div class="small text-muted">Solicitação #${id} · ${Cliente.dataHora(s.dataCriacao)}</div></div>
        <div class="d-flex align-items-center gap-3">${s.orcamento && s.status === 'ORCAMENTO_ENVIADO' ? `<strong>${CF.brl(s.orcamento.valor)}</strong>` : ''}${CF.selo(s.status)}
          <button class="btn btn-sm btn-outline-primary" data-acao="detalhe" aria-expanded="${aberto}">${aberto ? 'Ocultar detalhes' : 'Ver detalhes'}</button></div>
      </div>
      <div class="cli-pedido-detalhe ${aberto ? '' : 'd-none'}">
        <h2 class="h6 mt-3">O que você pediu</h2>
        <div class="mb-2" style="white-space:pre-wrap">${CF.esc(s.descricao)}</div>
        ${linha('Quantidade', s.quantidade)}${linha('Tamanho', s.tamanho)}${linha('Cor', s.cor)}${linha('Material', s.material)}${linha('Acabamento', s.acabamento)}${linha('Observações', s.observacoes)}
        ${orcamentoHtml(s)}
        ${acoesHtml(s)}
      </div>
    </article>`;
    }

    function desenhar() {
        $('listaSolicitacoes').innerHTML = solicitacoes.length
            ? solicitacoes.map(solicitacaoHtml).join('')
            : `<div class="cf-card"><div class="cf-vazio"><i class="bi bi-brush"></i>Você ainda não pediu nenhuma personalização.<br>
          <span class="small">Produtos marcados como “Personalizável” na vitrine aceitam pedidos sob medida.</span><br>
          <a class="btn btn-primary btn-sm mt-3" href="${CF.url('/')}">Ver produtos</a></div></div>`;
    }

    async function carregar() {
        try {
            solicitacoes = CF.lista(await CF.api(R.solicitacoes));
        } catch (e) { CF.erro(e); solicitacoes = []; }
        if (primeiraCarga) {   // o que está esperando resposta do cliente já abre aberto
            solicitacoes.filter((s) => s.status === 'ORCAMENTO_ENVIADO').forEach((s) => abertos.add(s.id));
            primeiraCarga = false;
        }
        desenhar();
    }

    $('listaSolicitacoes').addEventListener('click', async (ev) => {
        const botao = ev.target.closest('[data-acao]');
        if (!botao) return;
        const cartao = botao.closest('.cli-pedido');
        const s = solicitacoes.find((x) => String(x.id) === cartao.dataset.id);
        if (!s) return;

        if (botao.dataset.acao === 'detalhe') {
            const detalhe = cartao.querySelector('.cli-pedido-detalhe');
            const abrir = detalhe.classList.toggle('d-none') === false;
            abrir ? abertos.add(s.id) : abertos.delete(s.id);
            botao.textContent = abrir ? 'Ocultar detalhes' : 'Ver detalhes';
            botao.setAttribute('aria-expanded', abrir);
        }
        if (botao.dataset.acao === 'aceitar') abrirAceite(s);
        if (botao.dataset.acao === 'recusar' && confirm('Recusar este orçamento? O vendedor poderá enviar uma nova proposta.')) {
            await CF.comCarregando(botao, async () => {
                try { await CF.api(R.solicitacao.recusar(s.id), { metodo: 'POST' }); CF.toast('Orçamento recusado.'); await carregar(); }
                catch (e) { CF.erro(e); await carregar(); }
            });
        }
    });

    // ---------- Aceitar orçamento (endereço + frete) ----------
    async function carregarEnderecos() {
        if (enderecos.length) return;
        try { enderecos = CF.lista(await CF.api(R.enderecos)); } catch (e) { CF.erro(e); enderecos = []; }
    }

    async function abrirAceite(s) {
        await carregarEnderecos();
        Object.assign(aceite, { s, opcoes: [], escolha: null, carregando: false, erro: '' });
        $('aceResumo').innerHTML = `<div class="fw-semibold">${CF.esc(s.produtoNome)}${s.quantidade > 1 ? ` × ${CF.esc(s.quantidade)}` : ''}</div>
          <div class="small text-muted">${CF.esc(s.lojaNome)} · produção em ${CF.esc(s.orcamento.prazoDias)} dia(s)</div>`;
        $('aceValor').textContent = CF.brl(s.orcamento.valor);
        $('aceEndereco').innerHTML = enderecos.length
            ? enderecos.map((e) => `<option value="${CF.esc(e.id)}">${CF.esc(Cliente.enderecoLinha(e))}</option>`).join('')
            : '<option value="">Nenhum endereço cadastrado</option>';
        modalAceite.show();
        cotar();
    }

    // Só a cotação MAIS RECENTE pode atualizar a tela (o cliente pode trocar de endereço rápido)
    async function cotar() {
        const versao = ++aceite.versao;
        const enderecoId = Number($('aceEndereco').value);
        Object.assign(aceite, { opcoes: [], erro: '', carregando: !!enderecoId });
        desenharAceite();
        if (!enderecoId) return;
        try {
            const r = await CF.api(`${R.solicitacao.frete(aceite.s.id)}?enderecoId=${enderecoId}`);
            if (versao !== aceite.versao) return;
            aceite.opcoes = r?.lojas?.[0]?.opcoes ?? [];
            aceite.escolha = aceite.opcoes[0]?.servicoId ?? null;   // a API devolve da mais barata para a mais cara
        } catch (e) {
            if (versao !== aceite.versao) return;
            aceite.erro = e.message || 'Erro desconhecido.';
        }
        aceite.carregando = false;
        desenharAceite();
    }

    const opcaoEscolhida = () => aceite.opcoes.find((o) => o.servicoId === aceite.escolha) ?? null;

    function desenharAceite() {
        if (aceite.carregando) {
            $('aceFrete').innerHTML = '<div class="text-muted small"><span class="spinner-border spinner-border-sm me-2" aria-hidden="true"></span>Calculando frete…</div>';
        } else if (aceite.opcoes.length) {
            $('aceFrete').innerHTML = `<div class="small fw-semibold mb-2"><i class="bi bi-truck me-1"></i>Frete</div>` +
                aceite.opcoes.map((o) => `<label class="cli-frete-opcao">
                  <input type="radio" name="aceFreteOpcao" value="${CF.esc(o.servicoId)}" ${o.servicoId === aceite.escolha ? 'checked' : ''}>
                  <span class="flex-grow-1">${CF.esc(o.servico)}${o.prazoDias != null ? `<span class="text-muted small ms-2">${CF.esc(o.prazoDias)} dia(s)</span>` : ''}</span>
                  <strong>${CF.brl(o.preco)}</strong></label>`).join('');
        } else {
            $('aceFrete').innerHTML = '';
        }

        const o = opcaoEscolhida();
        const base = Number(aceite.s?.orcamento?.valor ?? 0);
        // Soma só para MOSTRAR; quem calcula e cobra de verdade é o backend
        $('aceValorFrete').textContent = aceite.carregando ? 'Calculando…' : o ? CF.brl(o.preco) : 'A calcular';
        $('aceTotal').textContent = CF.brl(base + (o ? Number(o.preco) : 0));

        let aviso = '';
        if (!enderecos.length) aviso = 'Cadastre um endereço de entrega para continuar.';
        else if (aceite.erro) aviso = `Não foi possível calcular o frete: ${aceite.erro}`;
        else if (!aceite.carregando && !aceite.opcoes.length && $('aceEndereco').value) aviso = 'Nenhuma opção de frete para este endereço. Tente outro endereço.';
        $('aceAviso').textContent = aviso;
        $('aceAviso').classList.toggle('d-none', !aviso);
        $('btnConfirmarAceite').disabled = !o || aceite.carregando;
    }

    $('aceEndereco').addEventListener('change', cotar);
    $('aceFrete').addEventListener('change', (ev) => {
        if (ev.target.name !== 'aceFreteOpcao') return;
        aceite.escolha = Number(ev.target.value);
        desenharAceite();
    });

    $('btnConfirmarAceite').addEventListener('click', async (ev) => {
        const o = opcaoEscolhida();
        const enderecoId = Number($('aceEndereco').value);
        if (!o || !enderecoId) return CF.toast('Escolha o endereço e o frete.', 'erro');
        await CF.comCarregando(ev.currentTarget, async () => {
            try {
                // valorEsperado é o frete que o cliente VIU: se mudar, o backend avisa em vez de cobrar outro valor
                await CF.api(R.solicitacao.aceitar(aceite.s.id), { metodo: 'POST', corpo: { enderecoId, servicoId: o.servicoId, valorEsperado: o.preco } });
                location.href = CF.url('/pedidos?novos=1');
            } catch (e) { CF.erro(e); cotar(); await carregar(); }   // ex.: frete mudou → mostra os valores atuais
        });
        desenharAceite();
    });

    await carregar();
})();
