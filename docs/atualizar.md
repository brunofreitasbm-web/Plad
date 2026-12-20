# Como receber as atualizações do Plad

O Android só atualiza um app instalado fora da Play Store trocando o APK inteiro. Para isso ser automático, use o **Obtainium**.

## Uma vez só
1. Instale o Obtainium (github.com/ImranR98/Obtainium, aba Releases) e abra.
2. Toque em **Adicionar app** e cole `https://github.com/brunofreitasbm-web/Plad`.
3. Toque em **Adicionar**. Ele baixa e instala a versão mais nova.
4. Nas configurações dele, deixe a verificação de atualizações ligada (ele avisa quando há versão nova).

## Quando houver mudança
O CI **não** publica APK a cada alteração. Para publicar uma versão:
1. No GitHub: aba **Actions** > **android** > **Run workflow** > branch **main**.
2. Em uns 4 minutos aparece uma Release nova (`v0.1.<número>`).
3. O Obtainium avisa; toque em atualizar e confirme a instalação (o Android sempre pede essa confirmação).

O número de versão sobe sozinho a cada publicação. A assinatura é sempre a mesma, então os dados do app são mantidos.
