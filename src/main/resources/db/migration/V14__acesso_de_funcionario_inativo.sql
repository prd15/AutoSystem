-- V14: funcionario inativo nao tem acesso ativo (FUN-04).
-- Daqui para a frente a API desativa o acesso ao inativar o funcionario; esta migration ajusta quem
-- ja estava inativo com o login ainda ativo. Reativar o funcionario nao reativa o acesso.
UPDATE usuarios
   SET ativo = FALSE
 WHERE ativo = TRUE
   AND funcionario_id IN (SELECT id FROM funcionarios WHERE status = 'inativo');
