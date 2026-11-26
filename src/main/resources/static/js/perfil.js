
(async () => {
    if (!Cliente.exigirLogin()) return;
    Cliente.desenharTopo();

    const $ = (id) => document.getElementById(id);
    const R = CF.rotas;

    function preencher(u) {
        $('perNome').value = u.nome || '';
        $('perUsuario').value = u.nomeUsuario || '';
        $('perTelefone').value = u.telefone || '';
        $('perEmail').textContent = u.email || '';
        $('perEmailInfo').textContent = u.emailConfirmado
            ? 'E-mail confirmado. Ele não pode ser alterado.'
            : 'E-mail ainda não confirmado.';
    }

    try { preencher(await CF.api(R.usuarioMe)); } catch (e) { CF.erro(e); }

    $('formPerfil').addEventListener('submit', async (ev) => {
        ev.preventDefault();
        const corpo = {
            nome: $('perNome').value.trim(),
            nomeUsuario: $('perUsuario').value.trim(),
            telefone: $('perTelefone').value.trim(),
        };
        if (!corpo.nome) return CF.toast('Informe o seu nome.', 'erro');
        if (!/^[A-Za-z0-9._-]{3,50}$/.test(corpo.nomeUsuario)) {
            return CF.toast('Nome de usuário inválido: use de 3 a 50 letras, números, ponto, hífen ou sublinhado.', 'erro');
        }
        await CF.comCarregando(ev.submitter, async () => {
            try {
                const u = await CF.api(R.usuarioMe, { metodo: 'PUT', corpo });
                CF.salvarUsuario({ ...CF.usuario(), ...u });   // o topo passa a mostrar o nome novo
                Cliente.desenharTopo();
                preencher(u);
                CF.toast('Dados atualizados.');
            } catch (e) { CF.erro(e); }   // ex.: "Este nome de usuário já está em uso."
        });
    });
})();