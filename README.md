# Câmeras do Tio

App Android que junta câmeras de segurança de várias marcas (Intelbras, Hikvision, Dahua, Imou, Tapo, Ezviz, Yoosee, Giga) num lugar só.

## Como adicionar uma câmera

1. Toque em **Adicionar câmera**.
2. Toque em **Escanear QR code da câmera** e aponte para a etiqueta embaixo dela.
3. O app procura a câmera no Wi-Fi sozinho. Se achar mais de uma, escolha na lista.
4. Dê um nome (ex.: Portão), confira a senha e toque em **Salvar câmera**.

O celular precisa estar no **mesmo Wi-Fi** das câmeras. Fora de casa, a imagem não aparece.

## Se a câmera não for encontrada

- Ative o **ONVIF** ou **RTSP** no app oficial da câmera (Mibo, Hik-Connect, Tapo, Imou…).
- Na Tapo: Configurações > Avançado > Conta da câmera (crie usuário e senha).
- Ou abra **Opções avançadas** e digite o IP da câmera.

## Como o APK é gerado

A cada alteração no repositório, o GitHub monta o app sozinho (aba **Actions**) e publica o arquivo `cameras-do-tio.apk` em **Releases**.
