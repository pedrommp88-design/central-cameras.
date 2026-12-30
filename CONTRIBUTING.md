# Contributing • Como contribuir

English below. Use apenas equipamentos próprios ou autorizados. Nunca publique IPs reais, senhas, URLs RTSP completas, QR codes, números de série ou imagens de ambientes privados.

## Português

1. Procure uma issue existente. Informe versão do app e do Android, modelo, firmware, resultado esperado e o observado. Use dados fictícios.
2. Crie uma branch no seu fork. Faça uma mudança por PR. Para um novo modelo, confira a tabela em Camera.kt e inclua um caso de teste.
3. Execute os testes do README e compile o APK. Indique o que foi verificado em aparelho, em emulador ou apenas por testes locais.
4. Teste câmera offline, permissão negada, retorno da tela ao vivo e reabertura do app. Registre limitações. Use imagens sintéticas na demonstração.

## English

Use only devices you own or have permission to test. Remove credentials, network addresses, serial numbers, QR codes and private footage from reports.

- Search existing issues first. Include app and Android versions, model, firmware, expected behavior and actual behavior.
- Work on a fork and keep each pull request focused. Include a regression test when changing a camera preset.
- Follow the README build and test instructions. Separate device results from emulator or local checks.
- Check offline behavior, denied permissions, leaving live view and reopening the app. Document any unsupported features. Use synthetic images for demos.

## PR checklist

- [ ] Reproduction steps and expected result
- [ ] Test output and device coverage
- [ ] No identifying information or signing files
- [ ] Documentation updated in both languages
