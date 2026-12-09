{{- define "confiance.nom" -}}
vinasign-confiance-{{ required "site est requis (a ou b)" .Values.site }}
{{- end -}}

{{- define "confiance.image" -}}
{{ required "image.registre est requis" .Values.image.registre }}/vinasign/confiance:{{ required "image.etiquette est requise" .Values.image.etiquette }}
{{- end -}}
