/* Cadastro em duas etapas: 1) dados da conta, 2) confirmação do e-mail (link enviado por e-mail). */
(() => {
    const $ = (id) => document.getElementById(id);
    const formCadastro = $('formCadastro');
    const formConfirmar = $('formConfirmar');
    const INTERVALO_REENVIO_MS = 60000; // o backend também limita; aqui é só para o botão não ser clicado em sequência

    const aviso = (elId, texto, tipo) => { const el = $(elId); el.className = `alert alert-${tipo}`; el.textContent = texto; };
    const soDigitos = (v) => v.replace(/\D/g, '');

    // Mesma regra do backend (dígitos verificadores do CPF). A API valida de novo: isto só avisa mais rápido.
    function cpfValido(cpf) {
        if (!/^\d{11}$/.test(cpf)) return false;
        if (/^(\d)\1{10}$/.test(cpf)) return false; // 111.111.111-11 etc.
        const digito = (tamanho) => {
            let soma = 0;
            for (let i = 0; i < tamanho; i++) soma += Number(cpf[i]) * (tamanho + 1 - i);
            const resto = (soma * 10) % 11;
            return resto === 10 ? 0 : resto;
        };
        return digito(9) === Number(cpf[9]) && digito(10) === Number(cpf[10]);
    }

    function mostrarEtapaConfirmar(email) {
        if (email) {
            $('textoConfirmar').textContent = `Enviamos um link de confirmação para ${email}. Clique nele para ativar a conta. Se preferir, cole o link ou o código abaixo.`;
            $('emailReenviar').value = email;
        }
        formCadastro.classList.add('d-none');
        formConfirmar.classList.remove('d-none');
    }

    // Confirma o e-mail com o token (vindo do link ou colado) e leva para o login.
    async function confirmar(token) {
        try {
            await CF.api(`${CF.rotas.confirmarEmail}?token=${encodeURIComponent(token)}`, { publico: true });
            location.href = CF.url('/login?cadastrado=1');
        } catch (e) { aviso('avisoConfirmar', e.message, 'danger'); } // link usado, inválido ou expirado
    }

    // O link do e-mail abre esta página com ?confirmar=<token>: a confirmação acontece sozinha.
    // (?confirmar=1, sem token, só abre a etapa 2, como antes.)
    const parametro = new URLSearchParams(location.search).get('confirmar');
    if (parametro) {
        mostrarEtapaConfirmar();
        if (/^[\w-]{20,}$/.test(parametro)) {
            aviso('avisoConfirmar', 'Confirmando seu e-mail…', 'info');
            confirmar(parametro);
        }
    }

    // Máscara simples do CPF enquanto digita (000.000.000-00)
    $('cpf').addEventListener('input', (e) => {
        const d = soDigitos(e.target.value).slice(0, 11);
        e.target.value = d.replace(/(\d{3})(\d)/, '$1.$2').replace(/(\d{3})(\d)/, '$1.$2').replace(/(\d{3})(\d{1,2})$/, '$1-$2');
    });

    // Máscara do Telefone enquanto digita ((00) 00000-0000 ou (00) 0000-0000)
    $('telefone').addEventListener('input', (e) => {
        let d = soDigitos(e.target.value).slice(0, 11);
        if (d.length > 10) {
            d = d.replace(/^(\d{2})(\d{5})(\d{4}).*/, '($1) $2-$3');
        } else if (d.length > 6) {
            d = d.replace(/^(\d{2})(\d{4})(\d{0,4}).*/, '($1) $2-$3');
        } else if (d.length > 2) {
            d = d.replace(/^(\d{2})(\d{0,5})/, '($1) $2');
        } else if (d.length > 0) {
            d = d.replace(/^(\d{0,2})/, '($1');
        }
        e.target.value = d;
    });

    // ---------- Etapa 1 ----------
    formCadastro.addEventListener('submit', async (ev) => {
        ev.preventDefault();
        const corpo = {
            nome: $('nome').value.trim(),
            nomeUsuario: $('nomeUsuario').value.trim(),
            email: $('email').value.trim(),
            cpf: soDigitos($('cpf').value),
            telefone: soDigitos($('telefone').value),
            senha: $('senha').value,
            confirmarSenha: $('confirmarSenha').value,
            perfil: formCadastro.querySelector('input[name=perfil]:checked').value,
        };

        // Validações rápidas no navegador; a API valida tudo de novo.
        if (!corpo.nome || !corpo.nomeUsuario || !corpo.email || !corpo.cpf || !corpo.senha) return aviso('aviso', 'Preencha todos os campos obrigatórios.', 'warning');
        if (!/^\S+@\S+\.\S+$/.test(corpo.email)) return aviso('aviso', 'Informe um e-mail válido.', 'warning');
        if (!cpfValido(corpo.cpf)) return aviso('aviso', 'CPF inválido. Confira os números digitados.', 'warning');
        if (!/^(?=.*[A-Za-z])(?=.*\d).{8,}$/.test(corpo.senha)) return aviso('aviso', 'A senha precisa ter 8 ou mais caracteres, com letra e número.', 'warning');
        if (corpo.senha !== corpo.confirmarSenha) return aviso('aviso', 'As senhas não são iguais.', 'warning');

        await CF.comCarregando(formCadastro.querySelector('button[type=submit]'), async () => {
            try {
                await CF.api(CF.rotas.cadastro, { metodo: 'POST', corpo, publico: true });
                CF.toast('Conta criada! Falta confirmar o e-mail.');
                mostrarEtapaConfirmar(corpo.email);
            } catch (e) { aviso('aviso', e.message, 'danger'); } // 422: e-mail, usuário ou CPF já usados
        });
    });

    // ---------- Etapa 2 ----------
    formConfirmar.addEventListener('submit', async (ev) => {
        ev.preventDefault();
        const bruto = $('tokenConfirmar').value.trim();
        if (!bruto) return aviso('avisoConfirmar', 'Cole o link ou o código de confirmação.', 'warning');
        const achado = bruto.match(/(?:token|confirmar)=([\w-]+)/); // aceita o link inteiro (da página ou da API) ou só o código
        const token = achado ? achado[1] : bruto;

        await CF.comCarregando(formConfirmar.querySelector('button[type=submit]'), () => confirmar(token));
    });

    // Reenviar o link: a resposta da API é sempre a mesma, exista ou não uma conta com esse e-mail
    $('btnReenviar').addEventListener('click', async (ev) => {
        const email = $('emailReenviar').value.trim();
        if (!/^\S+@\S+\.\S+$/.test(email)) return aviso('avisoConfirmar', 'Informe o e-mail cadastrado para reenviar o link.', 'warning');
        const botao = ev.currentTarget;
        botao.disabled = true;
        try {
            const resposta = await CF.api(CF.rotas.reenviarConfirmacao, { metodo: 'POST', corpo: { email }, publico: true });
            aviso('avisoConfirmar', resposta?.mensagem ?? 'Pronto. Confira seu e-mail.', 'success');
        } catch (e) { aviso('avisoConfirmar', e.message, 'danger'); }
        setTimeout(() => { botao.disabled = false; }, INTERVALO_REENVIO_MS);
    });
})();