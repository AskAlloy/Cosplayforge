/* Carrinho: itens agrupados por loja,
frete por loja (SuperFrete) e criação dos pedidos (1 por loja).
*/

(async () => {
    if (!Cliente.exigirLogin()) return;
    Cliente.desenharTopo();

    const $ = (id) => document.getElementById(id);
    const R = CF.rotas;
    const estado = {
        carrinho: { lojas: [], total: 0 },
        enderecos: [],
        frete: { lojas: [], carregando: false, erro: '' }, // última cotação recebida da API
        escolhas: {},                                      // lojaId -> servicoId que o cliente escolheu
    };
    let versaoCotacao = 0; // identifica a cotação mais recente (ver cotarFrete)

    // ---------- Dados ----------
    async function carregarCarrinho() {
        try { estado.carrinho = await CF.api(R.carrinho.ver); } catch (e) { CF.erro(e); }
        await cotarFrete(); // redesenha a tela e recalcula o frete
    }

    async function carregarEnderecos() {
        try { estado.enderecos = CF.lista(await CF.api(R.enderecos)); } catch (e) { CF.erro(e); estado.enderecos = []; }
        $('selEndereco').innerHTML = estado.enderecos.length
            ? estado.enderecos.map((e) => `<option value="${CF.esc(e.id)}">${CF.esc(Cliente.enderecoLinha(e))}</option>`).join('')
            : '<option value="">Nenhum endereço cadastrado</option>';
        await cotarFrete();
    }

    // Pede à API as opções de frete de cada loja para o endereço escolhido.
    // Pode ser chamada várias vezes em sequência (o cliente troca de endereço, muda a quantidade...):
    // cada chamada ganha um número, e só a MAIS RECENTE tem direito de atualizar a tela.
    async function cotarFrete() {
        const versao = ++versaoCotacao;
        const enderecoId = Number($('selEndereco').value);
        const itens = (estado.carrinho?.lojas ?? []).flatMap((l) => l.itens);
        const cotavel = enderecoId && itens.length && itens.every((i) => i.disponivel);

        estado.frete = { lojas: [], carregando: !!cotavel, erro: '' };
        desenhar();
        if (!cotavel) return;

        try {
            const resposta = await CF.api(`${R.frete}?enderecoId=${enderecoId}`);
            if (versao !== versaoCotacao) return; // chegou uma resposta velha: já existe uma cotação mais nova
            estado.frete = { lojas: resposta?.lojas ?? [], carregando: false, erro: '' };
            manterEscolhas();
        } catch (e) {
            if (versao !== versaoCotacao) return;
            estado.frete = { lojas: [], carregando: false, erro: e.message || 'Erro desconhecido.' };
        }
        desenhar();
    }

    // Mantém o frete que o cliente já tinha escolhido, se ele ainda existir; senão, a opção mais barata
    // (a API devolve as opções da mais barata para a mais cara).
    function manterEscolhas() {
        const novas = {};
        estado.frete.lojas.forEach((l) => {
            const anterior = estado.escolhas[l.lojaId];
            if (l.opcoes.some((o) => o.servicoId === anterior)) novas[l.lojaId] = anterior;
            else if (l.opcoes.length) novas[l.lojaId] = l.opcoes[0].servicoId;
        });
        estado.escolhas = novas;
    }

    // Todas as ações do carrinho devolvem o carrinho atualizado; o peso muda, então o frete é recalculado
    async function agir(chamada) {
        try { estado.carrinho = await chamada(); Cliente.atualizarContador(estado.carrinho); await cotarFrete(); }
        catch (e) { CF.erro(e); await carregarCarrinho(); } // ex.: estoque insuficiente → recarrega os valores reais
    }

    // ---------- Tela ----------
    const freteDaLoja = (lojaId) => estado.frete.lojas.find((f) => f.lojaId === lojaId);
    const freteEscolhido = (lojaId) =>
        freteDaLoja(lojaId)?.opcoes.find((o) => o.servicoId === estado.escolhas[lojaId]) ?? null;
    const prazo = (dias) => (dias == null ? '' : `${dias} dia(s)`);

    function itemHtml(i) {
        const id = CF.esc(i.produtoId);
        return `<div class="cli-item" data-produto="${id}">
      <div class="cli-thumb"><i class="bi bi-box-seam"></i>${i.imagem ? `<img src="${CF.esc(i.imagem)}" alt="" loading="lazy">` : ''}</div>
      <div><div class="fw-semibold">${CF.esc(i.nome)}</div>
        <div class="small text-muted">${CF.brl(i.precoUnitario)} cada</div>
        ${i.disponivel ? '' : `<div class="small text-danger mt-1">Indisponível no momento${i.estoque != null ? ` (estoque: ${CF.esc(i.estoque)})` : ''}</div>`}</div>
      <div class="cli-qtd">
        <button type="button" data-acao="menos" aria-label="Diminuir">−</button>
        <input type="number" min="1" step="1" value="${CF.esc(i.quantidade)}" data-acao="qtd" aria-label="Quantidade de ${CF.esc(i.nome)}">
        <button type="button" data-acao="mais" aria-label="Aumentar">+</button></div>
      <div class="cli-sub">${CF.brl(i.subtotal)}</div>
      <button class="btn btn-sm btn-outline-danger" data-acao="remover" aria-label="Remover ${CF.esc(i.nome)}"><i class="bi bi-trash"></i></button>
    </div>`;
    }

    // Bloco de frete de UMA loja: as opções vêm da API; o cliente escolhe uma (rádio)
    function freteHtml(l) {
        if (estado.frete.carregando) {
            return `<div class="cli-frete text-muted small"><span class="spinner-border spinner-border-sm me-2" aria-hidden="true"></span>Calculando frete…</div>`;
        }
        const f = freteDaLoja(l.lojaId);
        if (!f) return ''; // sem endereço, com erro ou com itens indisponíveis: o resumo explica o motivo
        if (!f.opcoes.length) {
            return `<div class="cli-frete small text-danger"><i class="bi bi-truck me-1"></i>Nenhuma opção de frete para este endereço.</div>`;
        }
        const lojaId = CF.esc(l.lojaId);
        return `<div class="cli-frete"><div class="small fw-semibold mb-2"><i class="bi bi-truck me-1"></i>Frete</div>
          ${f.opcoes.map((o) => `<label class="cli-frete-opcao">
            <input type="radio" name="frete-${lojaId}" data-loja="${lojaId}" value="${CF.esc(o.servicoId)}"
              ${estado.escolhas[l.lojaId] === o.servicoId ? 'checked' : ''}>
            <span class="flex-grow-1">${CF.esc(o.servico)}<span class="text-muted small ms-2">${CF.esc(prazo(o.prazoDias))}</span></span>
            <strong>${CF.brl(o.preco)}</strong></label>`).join('')}</div>`;
    }

    function desenhar() {
        const lojas = estado.carrinho?.lojas ?? [];
        $('lojasCarrinho').innerHTML = lojas.length
            ? lojas.map((l) => `<section class="cf-card mb-3">
          <div class="cli-loja-cab"><span><i class="bi bi-shop me-2"></i>${CF.esc(l.lojaNome)}</span>
            <span class="text-muted small fw-normal">Subtotal ${CF.brl(l.subtotal)}</span></div>
          ${l.itens.map(itemHtml).join('')}
          ${freteHtml(l)}</section>`).join('')
            : `<div class="cf-card"><div class="cf-vazio"><i class="bi bi-bag"></i>Seu carrinho está vazio.<br>
          <a class="btn btn-primary btn-sm mt-3" href="${CF.url('/')}">Ver produtos</a></div></div>`;
        $('btnLimpar').classList.toggle('d-none', !lojas.length);
        $('resTotal').textContent = CF.brl(estado.carrinho?.total);
        desenharResumo();
    }

    function desenharResumo() {
        const lojas = estado.carrinho?.lojas ?? [];
        const itens = lojas.flatMap((l) => l.itens);
        const escolhidos = lojas.map((l) => freteEscolhido(l.lojaId));
        const freteCompleto = lojas.length > 0 && escolhidos.every(Boolean);
        // Esta soma é só para MOSTRAR; quem calcula e cobra de verdade é o backend
        const frete = freteCompleto ? escolhidos.reduce((soma, o) => soma + Number(o.preco), 0) : null;

        $('resFrete').textContent = !itens.length ? '—' : estado.frete.carregando ? 'Calculando…' : frete === null ? 'A calcular' : CF.brl(frete);
        $('resGeral').textContent = CF.brl(Number(estado.carrinho?.total ?? 0) + (frete ?? 0));
        $('btnRecotar').classList.toggle('d-none', !estado.frete.erro);

        let aviso = '';
        if (itens.some((i) => !i.disponivel)) aviso = 'Há itens indisponíveis. Remova-os ou ajuste a quantidade para continuar.';
        else if (itens.length && !estado.enderecos.length) aviso = 'Cadastre um endereço de entrega para finalizar.';
        else if (estado.frete.erro) aviso = `Não foi possível calcular o frete: ${estado.frete.erro}`;
        else if (estado.frete.lojas.some((f) => !f.opcoes.length)) aviso = 'Uma das lojas não tem frete disponível para este endereço. Tente outro endereço.';
        $('avisoResumo').textContent = aviso;
        $('avisoResumo').classList.toggle('d-none', !aviso);
        $('btnFinalizar').disabled = !itens.length || !!aviso || estado.frete.carregando || !freteCompleto;
    }

    // ---------- Ações ----------
    $('lojasCarrinho').addEventListener('click', (ev) => {
        const botao = ev.target.closest('[data-acao]');
        const linha = ev.target.closest('.cli-item');
        if (!botao || !linha || botao.tagName === 'INPUT') return;
        const produtoId = linha.dataset.produto;
        const atual = Number(linha.querySelector('input').value);
        if (botao.dataset.acao === 'remover' || (botao.dataset.acao === 'menos' && atual <= 1)) agir(() => CF.api(R.carrinho.item(produtoId), { metodo: 'DELETE' }));
        else agir(() => CF.api(R.carrinho.item(produtoId), { metodo: 'PUT', corpo: { quantidade: atual + (botao.dataset.acao === 'mais' ? 1 : -1) } }));
    });

    $('lojasCarrinho').addEventListener('change', (ev) => {
        // O cliente trocou o serviço de frete de uma loja (PAC, SEDEX...): só o resumo muda
        if (ev.target.name?.startsWith('frete-')) {
            estado.escolhas[Number(ev.target.dataset.loja)] = Number(ev.target.value);
            return desenharResumo();
        }
        if (ev.target.dataset.acao !== 'qtd') return;
        const produtoId = ev.target.closest('.cli-item').dataset.produto;
        const quantidade = Number(ev.target.value);
        if (!Number.isInteger(quantidade) || quantidade < 0) { CF.toast('Informe uma quantidade válida.', 'erro'); return carregarCarrinho(); }
        agir(() => CF.api(R.carrinho.item(produtoId), { metodo: 'PUT', corpo: { quantidade } })); // 0 remove o item
    });

    $('selEndereco').addEventListener('change', cotarFrete);
    $('btnRecotar').addEventListener('click', cotarFrete);

    $('btnLimpar').addEventListener('click', () => {
        if (confirm('Remover todos os itens do carrinho?')) agir(() => CF.api(R.carrinho.ver, { metodo: 'DELETE' }));
    });

    $('btnFinalizar').addEventListener('click', async (ev) => {
        const enderecoId = Number($('selEndereco').value);
        if (!enderecoId) return CF.toast('Escolha o endereço de entrega.', 'erro');

        // Uma escolha por loja. valorEsperado é o preço que o cliente VIU: se mudar, o backend avisa.
        const fretes = (estado.carrinho?.lojas ?? []).map((l) => {
            const o = freteEscolhido(l.lojaId);
            return o ? { lojaId: l.lojaId, servicoId: o.servicoId, valorEsperado: o.preco } : null;
        });
        if (!fretes.length || fretes.some((f) => f === null)) return CF.toast('Escolha o frete de cada loja.', 'erro');

        await CF.comCarregando(ev.currentTarget, async () => {
            try {
                const pedidos = await CF.api(R.pedidos, { metodo: 'POST', corpo: { enderecoId, fretes } });
                location.href = CF.url(`/pedidos?novos=${CF.lista(pedidos).length}`);
            } catch (e) { CF.erro(e); await carregarCarrinho(); } // ex.: o frete mudou → recota e mostra os valores atuais
        });
        desenharResumo(); // o comCarregando reabilita o botão; aqui devolvemos o estado correto
    });

    await Promise.all([carregarCarrinho(), carregarEnderecos()]);
})();