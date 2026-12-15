-- El tipo de clase ya no tiene que ser uno de la lista: el admin puede escribir el suyo
-- («WOD», «Halterofilia», «Kids»…). Si no coincide con ninguno de la lista, category = 'OTRA'
-- y el nombre escrito se guarda en category_label.
ALTER TABLE gym_classes ADD COLUMN category_label VARCHAR(40);
