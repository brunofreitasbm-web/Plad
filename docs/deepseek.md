# DeepSeek no Plad (opcional)

O DeepSeek pode fazer a análise (relatório, glossário, chat) e a transcrição, no lugar do Claude e do AssemblyAI.

## Como ligar
1. Crie a chave em platform.deepseek.com (menu "API keys") e coloque saldo na conta.
2. No Plad: Ajustes > Conexões > cole em "Chave do DeepSeek". A chave fica guardada com criptografia no celular e nunca entra no backup.
3. Escolha "IA da análise" = DeepSeek e/ou "Serviço de voz para texto" = DeepSeek. A troca vale na próxima gravação processada.
4. Opcional: modelo (Flash é o padrão; V4 Pro é mais capaz), raciocínio (desligado por padrão) e tamanho do pedaço de áudio.

## O que muda
- **Sem separação de falantes.** A voz do DeepSeek devolve só o texto, sem dizer quem falou nem marcar o tempo de cada palavra. Todo o texto sai como "Voz"; o relatório infere quem falou pelo contexto, sem inventar nomes, e a ata mostra "Sem separação de falantes neste serviço de voz.".
- **Limite de 120 s / 8 MiB por envio.** O Plad corta o áudio em pedaços de 100 s (ajustável de 30 a 110 s), converte cada um para WAV 16 kHz mono (cerca de 3,2 MB) e envia um por um. Se o DeepSeek estiver ocupado (429/503/504), espera e tenta de novo; se um pedaço falhar de vez, a transcrição inteira falha com aviso, sem entregar texto com buracos.
- **Gravações longas.** O progresso (pedaços já transcritos) fica num arquivo ao lado do áudio, então uma gravação de 1h30 (~54 pedaços) continua de onde parou. Cada segmento da transcrição cobre um pedaço, então a precisão dos minutos citados é de ~100 s.
- O idioma é detectado pelo serviço; os ajustes de idioma, falantes e glossário de voz não se aplicam.

## Privacidade
O áudio vai direto na requisição (sem upload prévio); o DeepSeek não guarda um arquivo que precise ser apagado, então "Apagar a cópia remota" não tem efeito aqui. O áudio local continua sendo apagado depois do relatório, como antes. O texto da conversa vai para os servidores do DeepSeek na análise.

## Custos publicados (conferir em platform.deepseek.com)
- Voz para texto: US$ 0,116 por hora (promoção de 50%: US$ 0,058/h).
- deepseek-flash: US$ 0,15 por 1 M tokens de entrada e US$ 0,60 por 1 M de saída fora do horário de pico; o dobro no pico.
- deepseek-v4-pro: US$ 0,66 de entrada e US$ 1,98 de saída por 1 M tokens.
