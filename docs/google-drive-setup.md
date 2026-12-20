# Conectar o Plad ao Google Drive

O Plad envia o relatório (só texto) para a sua conta do Google Drive. Ele usa a permissão `drive.file`, que só enxerga os arquivos que o próprio Plad criou. Você faz esta configuração uma vez.

## 1. Pegar o SHA-1 da chave do app

> O app é assinado com a chave fixa do repositório (`keystore/plad.jks`), tanto no seu computador quanto no GitHub Actions. O SHA-1 dela é
> `98:00:29:00:B6:58:08:54:DF:95:7E:E8:58:F7:72:32:DF:C7:30:A8`. Pode usar esse valor direto no passo 4 e pular o resto deste passo.
> Para conferir: `keytool -list -v -keystore keystore/plad.jks -storepass plad-app`.

Na pasta do projeto:

```
./gradlew :androidApp:signingReport
```

Copie a linha `SHA1:` da variante `debug` (para testar) e, se você assina o APK com outra keystore, também a dessa. Se o APK vem do GitHub Actions, use o SHA-1 da keystore que o workflow usa. Cada keystore diferente precisa do seu próprio cliente OAuth (passo 4).

## 2. Criar o projeto no Google Cloud

1. Entre em https://console.cloud.google.com com a conta que vai usar.
2. Barra superior, seletor de projetos, **Novo projeto**. Nome: `Plad`. **Criar**.
3. Menu, **APIs e serviços**, **Biblioteca**. Procure **Google Drive API** e clique em **Ativar**.

## 3. Tela de consentimento OAuth

1. **APIs e serviços**, **Tela de consentimento OAuth** (ou **Google Auth Platform**, **Branding**).
2. Tipo de usuário: **Externo**. Nome do app: `Plad`. E-mail de suporte e de contato: o seu.
3. **Escopos**, **Adicionar escopo**: marque `.../auth/drive.file` ("Ver, editar, criar e excluir somente os arquivos do Google Drive usados com este app"). Esse escopo não é sensível e não exige verificação do Google.
4. **Usuários de teste**: adicione o seu e-mail do Google. Enquanto o app estiver em "Teste", só quem está nessa lista consegue entrar. Para uso pessoal isso basta. (No modo teste, a permissão expira em 7 dias e o Plad pede para você entrar de novo; para evitar, clique em **Publicar app**, o que não exige revisão para este escopo.)

## 4. Criar o cliente OAuth do Android

1. **APIs e serviços**, **Credenciais**, **Criar credenciais**, **ID do cliente OAuth**.
2. Tipo de aplicativo: **Android**.
3. Nome: `Plad Android`.
4. Nome do pacote: `com.plad.app`
5. Impressão digital do certificado SHA-1: cole o valor do passo 1.
6. **Criar**. Não há chave para copiar nem colocar no app: o Google reconhece o app pelo pacote e pelo SHA-1.

## 5. Entrar no app

1. Instale o APK com o SHA-1 cadastrado.
2. Ajustes, **Conexões**, **Enviar relatórios ao Google Drive** ligado, depois **Conectar Google Drive**.
3. Escolha a conta e aceite a permissão. A tela mostra o aviso "app não verificado" no modo teste: **Avançado**, **Continuar**.
4. Pronto. A partir do próximo relatório pronto, o Plad cria `Plad/2026-12/` no seu Drive e coloca lá um Google Doc. Se o relatório for gerado de novo, o mesmo Doc é atualizado.

## Problemas comuns

- **"Erro 10" ou "developer error" ao entrar**: o pacote ou o SHA-1 do cliente OAuth não bate com o do APK instalado. Confira os dois no passo 4.
- **"Acesso bloqueado"**: seu e-mail não está em Usuários de teste (passo 3.4).
- **Nada chega ao Drive**: veja se a Drive API está ativada (passo 2.3) e se o ajuste está ligado. Sem internet, o envio tenta de novo sozinho.
- **Mudei a pasta do lugar**: tudo bem, o Plad a acha de novo pelo nome (dentro do que ele mesmo criou). Se você renomear a pasta principal, o Plad cria outra com o nome do ajuste.
